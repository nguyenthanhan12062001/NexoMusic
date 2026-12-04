package com.example.display

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.Display
import android.view.Surface
import android.view.View
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlin.math.abs

data class DisplayModeCandidate(
    val modeId: Int,
    val physicalWidth: Int,
    val physicalHeight: Int,
    val refreshRate: Float,
    val isSeamlessFromCurrent: Boolean = true,
)

data class DisplayRefreshProfile(
    val currentModeId: Int,
    val currentRefreshRate: Float,
    val maxSupportedRefreshRate: Float,
    val supportedRefreshRates: List<Float>,
    val bestModeForMaxRate: DisplayModeCandidate?,
    val supportsNativeArr: Boolean,
)

data class RefreshPolicyDecision(
    val targetWindowRefreshRate: Float,
    val preferredDisplayModeId: Int,
    val preferHighCategoryView: Boolean,
    val surfaceFrameRate: Float,
)

/**
 * Pure policy engine for Adaptive High Refresh Rate without Android framework dependencies.
 * Supports arbitrary integer and fractional refresh rates (e.g., 59.94Hz, 60Hz, 75Hz, 90Hz,
 * 119.88Hz, 120Hz, 144Hz) while guarding resolution, battery saver, thermals, and lifecycle.
 */
object AdaptiveRefreshRatePolicy {

    private const val RATE_EPSILON_HZ = 0.05f
    private const val MODE_SWITCH_THRESHOLD_HZ = 0.5f

    fun buildDisplayProfile(
        currentMode: DisplayModeCandidate,
        supportedModes: List<DisplayModeCandidate>,
        supportsNativeArr: Boolean,
    ): DisplayRefreshProfile {
        val sameResolutionModes = supportedModes
            .filter {
                it.physicalWidth == currentMode.physicalWidth &&
                    it.physicalHeight == currentMode.physicalHeight &&
                    it.refreshRate > 0f
            }
            .ifEmpty { listOf(currentMode) }

        val sortedModes = sameResolutionModes.sortedWith(
            compareByDescending<DisplayModeCandidate> { it.refreshRate }
                .thenByDescending { it.isSeamlessFromCurrent }
                .thenBy { if (it.modeId == currentMode.modeId) 0 else 1 }
        )

        val distinctRates = mutableListOf<Float>()
        sortedModes.forEach { mode ->
            if (distinctRates.none { abs(it - mode.refreshRate) < RATE_EPSILON_HZ }) {
                distinctRates.add(mode.refreshRate)
            }
        }
        distinctRates.sort()

        val bestMode = sortedModes.firstOrNull()
        val maxRate = bestMode?.refreshRate?.takeIf { it > 0f }
            ?: currentMode.refreshRate.coerceAtLeast(60f)

        return DisplayRefreshProfile(
            currentModeId = currentMode.modeId,
            currentRefreshRate = currentMode.refreshRate.coerceAtLeast(1f),
            maxSupportedRefreshRate = maxRate,
            supportedRefreshRates = distinctRates.ifEmpty { listOf(currentMode.refreshRate) },
            bestModeForMaxRate = bestMode,
            supportsNativeArr = supportsNativeArr,
        )
    }

    fun resolvePolicy(
        profile: DisplayRefreshProfile,
        isForeground: Boolean,
        isPowerSaveMode: Boolean,
        isThermalConstrained: Boolean,
        isMotionActive: Boolean,
        sdkInt: Int,
    ): RefreshPolicyDecision {
        if (!isForeground || isPowerSaveMode || isThermalConstrained) {
            return RefreshPolicyDecision(
                targetWindowRefreshRate = 0f,
                preferredDisplayModeId = 0,
                preferHighCategoryView = false,
                surfaceFrameRate = 0f,
            )
        }

        val maxRate = profile.maxSupportedRefreshRate
        val bestMode = profile.bestModeForMaxRate

        // On Android 15+ devices with HAL-level Adaptive Refresh Rate (ARR), allow Window ARR
        // power savings to ramp down when idle and request High category during active motion.
        if (sdkInt >= 35 && profile.supportsNativeArr) {
            return RefreshPolicyDecision(
                targetWindowRefreshRate = 0f,
                preferredDisplayModeId = 0,
                preferHighCategoryView = isMotionActive,
                surfaceFrameRate = if (isMotionActive) maxRate else 0f,
            )
        }

        val shouldSelectModeId = bestMode != null &&
            bestMode.modeId != 0 &&
            bestMode.modeId != profile.currentModeId &&
            (bestMode.refreshRate - profile.currentRefreshRate) > MODE_SWITCH_THRESHOLD_HZ &&
            (sdkInt < 30 || bestMode.isSeamlessFromCurrent)

        return RefreshPolicyDecision(
            targetWindowRefreshRate = maxRate,
            preferredDisplayModeId = if (shouldSelectModeId) bestMode!!.modeId else 0,
            preferHighCategoryView = sdkInt >= 35 && isMotionActive,
            surfaceFrameRate = maxRate,
        )
    }
}

/**
 * Automatically adapts Nexo Music's rendering frame rate to the device's actual Display modes
 * without exposing manual FPS settings.
 *
 * Rendering architecture note:
 * Nexo Music renders 100% of its UI via Jetpack Compose inside a standard Window/DecorView
 * (strictly VSYNC-synchronized and demand-driven via Choreographer, producing 0 idle frames).
 * No native C++ OpenGL/Vulkan Frame Pacing (Swappy) loop is needed or appropriate here.
 * For any explicit [Surface] (e.g., future video/visualizer surface), [applyToSurface] wraps
 * [Surface.setFrameRate] with seamless switching and idle clearing.
 */
class AdaptiveRefreshRateManager(
    private val activity: Activity,
) : DefaultLifecycleObserver {

    private val appContext = activity.applicationContext
    private val displayManager = appContext.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var isForeground: Boolean = false
    private var isMotionActive: Boolean = false
    private var listenersRegistered: Boolean = false
    private var thermalListener: Any? = null

    private var currentProfile: DisplayRefreshProfile? = null
    private var lastAppliedDecision: RefreshPolicyDecision? = null
    private var lastSurfaceTarget: Pair<Int, Float>? = null

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {
            refreshAndApply(force = false)
        }

        override fun onDisplayRemoved(displayId: Int) {
            refreshAndApply(force = false)
        }

        override fun onDisplayChanged(displayId: Int) {
            val activeDisplayId = resolveActiveDisplay()?.displayId
            if (activeDisplayId == null || activeDisplayId == displayId) {
                refreshAndApply(force = false)
            }
        }
    }

    private val powerSaveReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) {
                applyResolvedPolicy(force = false)
            }
        }
    }

    fun attachTo(lifecycleOwner: LifecycleOwner) {
        lifecycleOwner.lifecycle.addObserver(this)
    }

    override fun onStart(owner: LifecycleOwner) {
        isForeground = true
        registerSystemListeners()
        configureArrWindowDefaults()
        refreshAndApply(force = true)
    }

    override fun onResume(owner: LifecycleOwner) {
        isForeground = true
        refreshAndApply(force = false)
    }

    override fun onStop(owner: LifecycleOwner) {
        isForeground = false
        unregisterSystemListeners()
        applyResolvedPolicy(force = true)
    }

    override fun onDestroy(owner: LifecycleOwner) {
        unregisterSystemListeners()
        owner.lifecycle.removeObserver(this)
    }

    fun setMotionActive(active: Boolean) {
        if (isMotionActive == active) return
        isMotionActive = active
        applyResolvedPolicy(force = false)
    }

    /**
     * Applies [Surface.setFrameRate] when an explicit [Surface] exists (API 30+),
     * avoiding redundant calls when the effective rate has not changed.
     */
    fun applyToSurface(surface: Surface?, clearWhenIdle: Boolean = false) {
        if (surface == null || !surface.isValid) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return

        val profile = currentProfile ?: readDisplayProfile().also { currentProfile = it }
        val decision = if (clearWhenIdle || profile == null) {
            RefreshPolicyDecision(0f, 0, false, 0f)
        } else {
            AdaptiveRefreshRatePolicy.resolvePolicy(
                profile = profile,
                isForeground = isForeground,
                isPowerSaveMode = isBatterySaverEnabled(),
                isThermalConstrained = isThermalConstrained(),
                isMotionActive = isMotionActive,
                sdkInt = Build.VERSION.SDK_INT,
            )
        }

        val targetRate = if (clearWhenIdle) 0f else decision.surfaceFrameRate
        val key = System.identityHashCode(surface) to targetRate
        if (lastSurfaceTarget == key) return
        lastSurfaceTarget = key

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                surface.setFrameRate(
                    targetRate,
                    Surface.FRAME_RATE_COMPATIBILITY_DEFAULT,
                    Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS,
                )
            } else {
                surface.setFrameRate(
                    targetRate,
                    Surface.FRAME_RATE_COMPATIBILITY_DEFAULT,
                )
            }
        }
    }

    private fun refreshAndApply(force: Boolean) {
        currentProfile = readDisplayProfile()
        applyResolvedPolicy(force = force)
    }

    private fun applyResolvedPolicy(force: Boolean) {
        val profile = currentProfile ?: readDisplayProfile()?.also { currentProfile = it } ?: return
        val decision = AdaptiveRefreshRatePolicy.resolvePolicy(
            profile = profile,
            isForeground = isForeground,
            isPowerSaveMode = isBatterySaverEnabled(),
            isThermalConstrained = isThermalConstrained(),
            isMotionActive = isMotionActive,
            sdkInt = Build.VERSION.SDK_INT,
        )

        if (!force && decision == lastAppliedDecision) return
        lastAppliedDecision = decision

        val window = activity.window ?: return
        val attrs = window.attributes
        var attrsChanged = false

        if (abs(attrs.preferredRefreshRate - decision.targetWindowRefreshRate) > 0.01f) {
            attrs.preferredRefreshRate = decision.targetWindowRefreshRate
            attrsChanged = true
        }
        if (attrs.preferredDisplayModeId != decision.preferredDisplayModeId) {
            attrs.preferredDisplayModeId = decision.preferredDisplayModeId
            attrsChanged = true
        }
        if (attrsChanged) {
            window.attributes = attrs
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            applyApi35ViewFrameRateCategory(window.decorView, decision.preferHighCategoryView)
        }
    }

    private fun configureArrWindowDefaults() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val window = activity.window ?: return
            runCatching {
                window.isFrameRatePowerSavingsBalanced = true
                window.setFrameRateBoostOnTouchEnabled(true)
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun applyApi35ViewFrameRateCategory(decorView: View, preferHigh: Boolean) {
        val targetCategory = if (preferHigh) {
            View.REQUESTED_FRAME_RATE_CATEGORY_HIGH
        } else {
            View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT
        }
        if (decorView.requestedFrameRate != targetCategory) {
            decorView.requestedFrameRate = targetCategory
        }
    }

    private fun readDisplayProfile(): DisplayRefreshProfile? {
        val display = resolveActiveDisplay() ?: return null
        val activeMode = display.mode ?: return null

        val seamlessRates: FloatArray = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { activeMode.alternativeRefreshRates }.getOrDefault(floatArrayOf())
        } else {
            floatArrayOf()
        }

        val currentCandidate = DisplayModeCandidate(
            modeId = activeMode.modeId,
            physicalWidth = activeMode.physicalWidth,
            physicalHeight = activeMode.physicalHeight,
            refreshRate = activeMode.refreshRate,
            isSeamlessFromCurrent = true,
        )

        val supportedCandidates = runCatching { display.supportedModes }
            .getOrDefault(emptyArray())
            .map { mode ->
                val isSeamless = mode.modeId == activeMode.modeId ||
                    seamlessRates.any { abs(it - mode.refreshRate) < 0.1f }
                DisplayModeCandidate(
                    modeId = mode.modeId,
                    physicalWidth = mode.physicalWidth,
                    physicalHeight = mode.physicalHeight,
                    refreshRate = mode.refreshRate,
                    isSeamlessFromCurrent = isSeamless,
                )
            }

        val arrSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching { display.hasArrSupport() }.getOrDefault(false)
        } else {
            false
        }

        return AdaptiveRefreshRatePolicy.buildDisplayProfile(
            currentMode = currentCandidate,
            supportedModes = supportedCandidates,
            supportsNativeArr = arrSupported,
        )
    }

    private fun resolveActiveDisplay(): Display? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { activity.display }.getOrNull()?.let { return it }
        }
        @Suppress("DEPRECATION")
        return runCatching {
            displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
                ?: activity.windowManager?.defaultDisplay
        }.getOrNull()
    }

    private fun isBatterySaverEnabled(): Boolean {
        return runCatching { powerManager?.isPowerSaveMode == true }.getOrDefault(false)
    }

    private fun isThermalConstrained(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val status = runCatching { powerManager?.currentThermalStatus }
            .getOrNull() ?: return false
        return status >= PowerManager.THERMAL_STATUS_MODERATE
    }

    private fun registerSystemListeners() {
        if (listenersRegistered) return
        listenersRegistered = true

        runCatching {
            displayManager?.registerDisplayListener(displayListener, mainHandler)
        }
        runCatching {
            val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(powerSaveReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                appContext.registerReceiver(powerSaveReceiver, filter)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = powerManager ?: return
            val listener = PowerManager.OnThermalStatusChangedListener { _ ->
                mainHandler.post { applyResolvedPolicy(force = false) }
            }
            thermalListener = listener
            runCatching { pm.addThermalStatusListener(listener) }
        }
    }

    private fun unregisterSystemListeners() {
        if (!listenersRegistered) return
        listenersRegistered = false

        runCatching { displayManager?.unregisterDisplayListener(displayListener) }
        runCatching { appContext.unregisterReceiver(powerSaveReceiver) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            (thermalListener as? PowerManager.OnThermalStatusChangedListener)?.let { listener ->
                runCatching { powerManager?.removeThermalStatusListener(listener) }
            }
            thermalListener = null
        }
    }
}
