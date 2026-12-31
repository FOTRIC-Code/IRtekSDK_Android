package com.fotric.cardinal.uvc

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fotric.cardinal.uvc.ui.theme.AcousticCyan
import com.fotric.cardinal.uvc.ui.theme.CloudBg
import com.fotric.cardinal.uvc.ui.theme.FaintText
import com.fotric.cardinal.uvc.ui.theme.OkGreen
import com.fotric.cardinal.uvc.ui.theme.WarnAmber
import com.fotric.cardinal.uvc.ui.theme.UVCAndroidSdkDemoTheme
import com.fotric.holley.uvc.FrameCallback
import com.fotric.holley.uvc.UVCDeviceInfo
import com.fotric.holley.uvc.UVCFrameRawData
import com.fotric.holley.uvc.UVCManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val UPGRADE_A_ASSET_NAME = "upgrade_a.bin"

internal fun formatUsbId(value: Int): String = "0x%04X".format(value and 0xFFFF)

internal fun formatUsbId(value: Short): String = formatUsbId(value.toInt())

class MainActivity : ComponentActivity() {
    companion object {
        private const val ACTION_USB_PERMISSION = "com.fotric.cardinal.uvc.USB_PERMISSION"
    }

    private lateinit var usbManager: UsbManager

    // 协程作用域，用于后台任务
    private val coroutineScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    /** 是否已获得 USB 权限（或无设备需授权），用于控制是否初始化 UVC SDK */
    private val usbPermissionReady = mutableStateOf(false)

    /** 收到 USB 权限拒绝且未看到弹窗时提示用户（如先授予相机权限） */
    private val usbPermissionDeniedHint = mutableStateOf(false)

    /** UVC SDK 是否已初始化 */
    private var uvcInited = false

    /** 相机权限通过后要请求 USB 权限的设备（部分设备需先有相机权限才弹 USB 对话框） */
    private var pendingDeviceForUsbAfterCamera: UsbDevice? = null

    /** 系统当前在线的 USB 设备名列表（插拔/回前台时刷新），供界面比对自动断开已拔出的连接 */
    private val onlineDeviceNames = mutableStateOf<List<String>>(emptyList())

    private fun refreshOnlineDevices() {
        onlineDeviceNames.value = usbManager.deviceList.keys.toList()
    }

    private val requestCameraLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) pendingDeviceForUsbAfterCamera?.let { requestUsbPermissionInternal(it) }
            pendingDeviceForUsbAfterCamera = null
        }

    private val usbPermissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (UsbManager.ACTION_USB_DEVICE_ATTACHED == intent.action) {
                val device: UsbDevice? = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                refreshOnlineDevices()
                device?.let { requestUsbPermission(it) }
            } else if (UsbManager.ACTION_USB_DEVICE_DETACHED == intent.action) {
                // 设备拔出：刷新在线列表；界面层比对后发现当前连接已不在线会自动断开清理
                val device: UsbDevice? = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                android.util.Log.d("MainActivity", "USB device detached: ${device?.deviceName}")
                refreshOnlineDevices()
            } else if (ACTION_USB_PERMISSION == intent.action) {
                // 打印所有 extras，便于排查 EXTRA_PERMISSION_GRANTED 为 false 的原因
                intent.extras?.keySet()?.forEach { key ->
                    val v = intent.extras?.get(key)
                    android.util.Log.d(
                        "MainActivity",
                        "USB_PERMISSION extra: key=$key type=${v?.javaClass?.simpleName} value=$v"
                    )
                }
                val device: UsbDevice? = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                // 兼容部分机型用 Integer 1/0 表示
                val grantedCompat = intent.extras?.get(UsbManager.EXTRA_PERMISSION_GRANTED)?.let {
                    when (it) {
                        is Boolean -> it; is Int -> it != 0; else -> granted
                    }
                } ?: granted
                android.util.Log.d(
                    "MainActivity",
                    "EXTRA_PERMISSION_GRANTED: raw=$granted key=${UsbManager.EXTRA_PERMISSION_GRANTED} resolved=$grantedCompat"
                )
                if (grantedCompat) {
                    device?.let {
                        android.util.Log.d(
                            "MainActivity",
                            "USB permission granted: VID=${formatUsbId(it.vendorId)}, PID=${formatUsbId(it.productId)}"
                        )
                    }
                    usbPermissionReady.value = true
                    initUvcIfNeeded()
                    refreshDeviceList()
                } else {
                    android.util.Log.w(
                        "MainActivity",
                        "USB permission denied (user denied or extra missing)"
                    )
                    usbPermissionDeniedHint.value = true
                }
            }
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // 初始化 USB Manager
        usbManager = getSystemService(Context.USB_SERVICE) as UsbManager
        refreshOnlineDevices()
        UVCManager.enableLog(true)
        // 注册 USB 广播接收器
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(ACTION_USB_PERMISSION)
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(
                usbPermissionReceiver,
                filter,
                android.content.Context.RECEIVER_EXPORTED
            )
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(usbPermissionReceiver, filter)
        }

        // 先处理 USB 权限：有设备则先请求权限，无设备或已有权限再初始化 UVC
        val deviceList = usbManager.deviceList
        val needPermission = deviceList.values.any { !usbManager.hasPermission(it) }

        when {
            deviceList.isEmpty() -> {
                // 无设备，直接视为就绪并初始化 UVC（插上设备后再请求权限）
                usbPermissionReady.value = true
                initUvcIfNeeded()
            }

            needPermission -> {
                // 有设备但未授权：先请求权限，等授权后再初始化 UVC
                usbPermissionReady.value = false
                deviceList.values.firstOrNull { !usbManager.hasPermission(it) }?.let {
                    requestUsbPermission(it)
                }
                // 若通过 Intent 带入了设备，也请求该设备权限
                intent.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)?.let {
                    requestUsbPermission(it)
                }
            }

            else -> {
                // 已有权限，直接就绪并初始化 UVC
                usbPermissionReady.value = true
                initUvcIfNeeded()
            }
        }

        setContent {
            UVCAndroidSdkDemoTheme {
                UVCContent(
                    modifier = Modifier.fillMaxSize(),
                    usbPermissionReady = usbPermissionReady.value,
                    usbPermissionDeniedHint = usbPermissionDeniedHint.value,
                    onlineDeviceNames = onlineDeviceNames.value,
                    onRefreshDeviceList = { refreshDeviceList() },
                    onRequestUsbPermission = { device -> requestUsbPermission(device) },
                    onEnterDevicePage = { enterDevicePage() },
                    usbManager = usbManager
                )
            }
        }
    }

    /** 在已获得 USB 权限的前提下初始化 UVC SDK（仅执行一次） */
    private fun initUvcIfNeeded() {
        if (uvcInited) return
        if (!UVCManager.init().isSuccess) {
            android.util.Log.e("MainActivity", "Failed to initialize UVC SDK")
            return
        }
        uvcInited = true
        UVCManager.enableLog(true)
        android.util.Log.d("MainActivity", "UVC SDK initialized (after USB permission)")
        val version = UVCManager.getSDKVersion().getOrNull()
        version?.let {
            android.util.Log.d(
                "MainActivity",
                "UVC SDK Version: $it"
            )
        }
        refreshDeviceList()
    }

    override fun onResume() {
        super.onResume()
        // 回前台时校正在线设备列表（兜底：部分机型拔出广播不可靠）
        refreshOnlineDevices()
        // 应用在前台时，检查是否有未授权的 USB 设备并请求权限
        // （部分机型/场景下插入设备时 ACTION_USB_DEVICE_ATTACHED 不会发给动态注册的接收器）
        usbManager.deviceList.values
            .firstOrNull { !usbManager.hasPermission(it) }
            ?.let { requestUsbPermission(it) }
    }

    /** 进入设备连接界面 */
    private fun enterDevicePage() {
        usbPermissionReady.value = true
        initUvcIfNeeded()
        refreshDeviceList()
    }

    override fun onDestroy() {
        coroutineScope.cancel() // 取消所有协程
        super.onDestroy()
        try {
            unregisterReceiver(usbPermissionReceiver)
        } catch (e: Exception) {
            // 忽略未注册的异常
        }
        UVCManager.cleanup()
    }

    /**
     * 请求 USB 设备权限（入口）。部分设备/ROM 在 USB 为摄像头时需先有相机权限才会弹出 USB 授权对话框，故先请求相机权限再请求 USB。
     */
    private fun requestUsbPermission(device: UsbDevice) {
        usbPermissionDeniedHint.value = false
        if (usbManager.hasPermission(device)) {
            android.util.Log.d(
                "MainActivity",
                "Already has permission for device: ${device.deviceName}"
            )
            usbPermissionReady.value = true
            initUvcIfNeeded()
            refreshDeviceList()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            pendingDeviceForUsbAfterCamera = device
            requestCameraLauncher.launch(Manifest.permission.CAMERA)
            android.util.Log.d(
                "MainActivity",
                "Requesting CAMERA permission first (required on some devices for USB camera dialog)"
            )
            return
        }
        requestUsbPermissionInternal(device)
    }

    /**
     * 实际发起 USB 权限请求。
     * Android U+ (API 34+) 要求：FLAG_MUTABLE 必须配合显式 Intent，故设置 setPackage。
     */
    private fun requestUsbPermissionInternal(device: UsbDevice) {
        if (usbManager.hasPermission(device)) {
            usbPermissionReady.value = true
            initUvcIfNeeded()
            refreshDeviceList()
            return
        }
        val intent = Intent(ACTION_USB_PERMISSION).apply {
            setPackage(packageName) // 显式 Intent，满足 U+ 对 FLAG_MUTABLE 的安全要求
        }
        val flags = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                android.app.PendingIntent.FLAG_MUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
            }

            else -> android.app.PendingIntent.FLAG_UPDATE_CURRENT
        }
        val permissionIntent = android.app.PendingIntent.getBroadcast(this, 0, intent, flags)
        val requested = usbManager.requestPermission(device, permissionIntent)
        android.util.Log.d(
            "MainActivity",
            "Requesting USB permission for device: ${device.deviceName}, requestPermission returned: $requested"
        )
    }

    /**
     * 刷新设备列表（Android 上从 UsbManager 取列表）
     */
    private fun refreshDeviceList() {
        val devices = UVCManager.getUVCList(usbManager)
        android.util.Log.d("MainActivity", "Refreshed: Found ${devices.size} UVC devices")
    }
}

/** 二级页面（设备 / 控制 / 日志），从右侧滑入覆盖主屏。 */
private enum class DemoPage { Device, Control, Log }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UVCContent(
    modifier: Modifier = Modifier,
    usbPermissionReady: Boolean,
    usbPermissionDeniedHint: Boolean = false,
    onlineDeviceNames: List<String> = emptyList(),
    onRefreshDeviceList: () -> Unit,
    onRequestUsbPermission: (UsbDevice) -> Unit,
    onEnterDevicePage: () -> Unit,
    usbManager: UsbManager
) {
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val frameProcessor = remember(context) { IRtekFileFrameProcessor(context) }
    val state = remember { UvcUiState() }
    val strings = remember(state.language) { appStringsOf(state.language) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showPaletteSheet by remember { mutableStateOf(false) }
    var currentPage by remember { mutableStateOf<DemoPage?>(null) }
    val accent = if (state.isAcoustic) AcousticCyan else MaterialTheme.colorScheme.primary

    fun releaseStream() {
        state.currentDevice?.let { dev ->
            try {
                UVCManager.setStreamCallback(dev, null, null)
            } catch (_: Exception) {
            }
        }
    }

    fun readAcousticDeviceText(dev: UVCDeviceInfo): String {
        val camera = UVCManager.getDeviceInfo(dev).getOrNull()?.let {
            "Model: ${it.model.trim()}, Serial: ${it.serialNo.trim()}"
        }
        val sensor = AcousticPreview.readSensorInfo(dev)
        val freq = AcousticPreview.readFreqRange(dev).second?.let { "Frequency: ${describeAcousticFreq(it)}" }
        val size = AcousticPreview.readResolution(dev)?.let { "Acoustic size: ${it.first}x${it.second}" }
        return listOfNotNull(camera, sensor, freq, size).joinToString("\n").ifEmpty { "-" }
    }

    fun runDeviceCommand(
        name: String,
        block: suspend (UVCDeviceInfo) -> String
    ) {
        val dev = state.currentDevice
        if (dev == null) {
            state.appendApiResult("$name: ${strings.connectDeviceFirst}")
            return
        }
        scope.launch {
            val detail = try {
                block(dev)
            } catch (e: Exception) {
                "${strings.exceptionPrefix}: ${e.message}"
            }
            state.appendApiResult("$name: $detail")
        }
    }

    fun connectFirstDevice() {
        val devices = UVCManager.getUVCList(usbManager)
        if (devices.isEmpty()) return
        val first = usbManager.deviceList.values.firstOrNull {
            usbManager.hasPermission(it)
        } ?: usbManager.deviceList.values.firstOrNull()
        if (first != null) {
            val connection = usbManager.openDevice(first)
            if (connection != null) {
                val fd = connection.fileDescriptor
                val deviceInfoForUvc = UVCDeviceInfo(
                    first.deviceName,
                    first.vendorId.toShort(),
                    first.productId.toShort()
                )
                if (UVCManager.loginByFd(fd, deviceInfoForUvc).isSuccess) {
                    state.usbConnection = connection
                    state.currentDevice = deviceInfoForUvc
                    state.appendApiResult(
                        strings.connected(
                            formatUsbId(first.vendorId),
                            formatUsbId(first.productId)
                        ) + " (${if (deviceInfoForUvc.isAcousticDevice()) strings.deviceModeAcoustic else strings.deviceModeThermal})"
                    )
                    scope.launch {
                        if (deviceInfoForUvc.isAcousticDevice()) {
                            state.deviceInfo = withContext(Dispatchers.IO) {
                                readAcousticDeviceText(deviceInfoForUvc)
                            }
                        } else {
                            val info = withContext(Dispatchers.IO) {
                                UVCManager.getDeviceInfo(deviceInfoForUvc).getOrNull()
                            }
                            val lensInfo = withContext(Dispatchers.IO) {
                                UVCManager.getLensInfo(deviceInfoForUvc).getOrNull()
                            }
                            info?.let {
                                state.deviceInfo =
                                    "Model: ${it.model.trim()}, Serial: ${it.serialNo.trim()}"
                            }
                            lensInfo?.let {
                                state.deviceInfo +=
                                    "  LensName: ${it.name.trim()}, RangesCount: ${it.rangesCount}"
                            }
                        }
                    }
                } else {
                    connection.close()
                    state.appendApiResult(strings.connectFailed)
                }
            }
        }
    }

    fun disconnectDevice() {
        if (state.isStreaming) {
            releaseStream()
            state.isStreaming = false
            state.clearPreview()
        }
        state.currentDevice?.let { dev ->
            try {
                val ok = UVCManager.logout(dev).isSuccess
                state.appendApiResult(strings.loggedOut(ok))
            } catch (e: Exception) {
                state.appendApiResult(strings.logoutException(e.message))
            }
        }
        try { state.usbConnection?.close() } catch (_: Exception) { }
        state.usbConnection = null
        state.currentDevice = null
        state.deviceInfo = null
        state.clearPreview()
        currentPage = null
        try { state.deviceCount = UVCManager.getUVCList(usbManager).size } catch (_: Exception) { }
    }

    fun startPreview() {
        val device = state.currentDevice ?: return
        if (device.isAcousticDevice()) {
            scope.launch {
                state.streamError = null
                state.lastFrameTimeMs = System.currentTimeMillis()
                state.isStreaming = true
                val ok = withContext(Dispatchers.IO) {
                    UVCManager.setStreamCallback(
                        device,
                        null,
                        object : FrameCallback {
                            override fun onFrameReceived(frame: UVCFrameRawData) {
                                if (!state.isStreaming) return
                                val rendered = (if (state.acousticSplOnly) {
                                    UVCManager.getSplImageFromFrame(device, frame)
                                } else {
                                    UVCManager.getAcousticImageFromFrame(device, frame)
                                }).getOrNull()
                                val bitmap = rendered?.bitmap ?: return
                                val summary = describeAcousticSummary(rendered.info?.summary)
                                mainHandler.post {
                                    state.lastFrameTimeMs = System.currentTimeMillis()
                                    state.previewBitmap = bitmap
                                    state.thermalFrameText = summary
                                    state.acousticMaxDb = rendered.info?.summary?.max?.value
                                    state.streamError = null
                                }
                            }
                        }
                    ).isSuccess
                }
                if (ok) {
                    state.appendApiResult(strings.previewAcousticStarted)
                } else {
                    releaseStream()
                    state.isStreaming = false
                    state.appendApiResult(strings.setStreamCallbackFailed)
                }
            }
            return
        }
        scope.launch {
            val frameList = withContext(Dispatchers.IO) {
                UVCManager.getFrameList(device).getOrNull() ?: emptyList()
            }
            if (frameList.isEmpty()) {
                state.appendApiResult(strings.noFrameFormat)
                return@launch
            }
            val frameInfo = frameList.firstOrNull {
                it.width.toInt() == 320 && it.height.toInt() == 244
            } ?: frameList.firstOrNull {
                it.width.toInt() == 320
            } ?: frameList.first()

            state.streamError = null
            state.thermalFrameText = strings.initializingFileSdk
            state.lastFrameTimeMs = System.currentTimeMillis()

            val thermalParams = withContext(Dispatchers.IO) {
                UVCManager.getThermalParams(device).getOrNull()
            }
            val lut = withContext(Dispatchers.IO) {
                UVCManager.getThermalLut(device).getOrNull()
            }
            ThermalLut.fromDevice(lut)?.let { state.thermalLut = it }
            val setupResult = withContext(Dispatchers.IO) {
                frameProcessor.configure(
                    frameInfo.width.toInt(),
                    frameInfo.height.toInt(),
                    thermalParams,
                    lut
                )
            }
            state.thermalFrameText = setupResult.message
            if (!setupResult.success) {
                state.streamError = setupResult.message
                state.appendApiResult(setupResult.message)
            }
            val flipMode = withContext(Dispatchers.IO) {
                UVCManager.getImageFlip(device).getOrNull()
            }
            flipMode?.let {
                state.selectedFlipMode = it.flipMode
                frameProcessor.applyImageFlipMode(it.flipMode)
            }

            state.isStreaming = true
            val ok = UVCManager.setStreamCallback(
                device,
                frameInfo,
                object : FrameCallback {
                    override fun onFrameReceived(frame: UVCFrameRawData) {
                        if (!state.isStreaming) return
                        if (frame.shutterState == 0) {
                            mainHandler.post {
                                state.lastFrameTimeMs = System.currentTimeMillis()
                                state.thermalFrameText =
                                    strings.shuttering(frame.frameNo, frame.lutLength)
                                state.streamError = null
                            }
                            return
                        }
                        val image = UVCManager.getThermalImageFromFrame(device, frame)
                        val measured = if (setupResult.success) {
                            frameProcessor.measureCenter(frame)
                        } else {
                            null
                        }
                        val frameLut = ThermalLut.fromFrame(frame)
                        if (frameLut != null) state.thermalLut = frameLut
                        val gain = image.getOrNull()?.info?.gain
                        val lut = frameLut ?: state.thermalLut
                        val gainText = if (gain != null && lut != null) {
                            "gain ${formatAcousticFloat(lut.adToCelsius(gain.min))}-${formatAcousticFloat(lut.adToCelsius(gain.max))} °C mode=${gain.mode}"
                        } else {
                            null
                        }
                        val frameDetail = listOfNotNull(measured?.message, gainText)
                            .joinToString(", ")
                            .ifEmpty { image.message }
                        mainHandler.post {
                            state.lastFrameTimeMs = System.currentTimeMillis()
                            state.thermalFrameText =
                                strings.stableFrame(
                                    frame.frameNo,
                                    frame.shutterState,
                                    frame.lutLength,
                                    frameDetail
                                )
                            image.getOrNull()?.bitmap?.let { state.previewBitmap = frameProcessor.applyFlipToPreview(it) }
                            state.centerMarkerTemp = measured?.centerTemp
                            state.streamError = if (image.isSuccess) null else image.message
                        }
                    }
                }).isSuccess
            if (ok) {
                state.appendApiResult(
                    strings.previewStarted(
                        frameInfo.width.toInt(),
                        frameInfo.height.toInt(),
                        frameInfo.format
                    )
                )
            } else {
                releaseStream()
                state.isStreaming = false
                state.thermalFrameText = ""
                state.appendApiResult(strings.setStreamCallbackFailed)
            }
        }
    }

    fun stopPreview() {
        releaseStream()
        state.isStreaming = false
        state.clearPreview()
        state.streamError = null
        state.appendApiResult(strings.previewStopped)
    }

    fun refreshDeviceInfo() {
        val dev = state.currentDevice ?: return
        scope.launch {
            if (dev.isAcousticDevice()) {
                val info = withContext(Dispatchers.IO) {
                    readAcousticDeviceText(dev)
                }
                state.deviceInfo = info
                state.appendApiResult("${strings.deviceModeAcoustic}: $info")
            } else {
                val resolution = withContext(Dispatchers.IO) {
                    UVCManager.getThermalResolution(dev).getOrNull()
                }
                val lens = withContext(Dispatchers.IO) {
                    UVCManager.getLensInfo(dev).getOrNull()
                }
                val ranges = lens?.ranges
                    ?.take(lens.rangesCount.toInt())
                    ?.joinToString { "[${it.id}: ${it.min}-${it.max}]" }
                    ?: "-"
                state.appendApiResult(
                    strings.deviceInfoRefreshed(
                        "${resolution?.width ?: "-"}x${resolution?.height ?: "-"}",
                        ranges
                    )
                )
            }
        }
    }

    fun getPalette() {
        val dev = state.currentDevice
        if (dev == null) {
            state.appendApiResult(strings.connectDeviceFirst)
            return
        }
        scope.launch {
            val acoustic = dev.isAcousticDevice()
            val loaded = withContext(Dispatchers.IO) {
                AcousticPreview.readPresetPalettes(dev, acoustic)
            }
            val presets = if (acoustic) {
                loaded.orEmpty()
            } else {
                loaded?.takeIf { it.isNotEmpty() } ?: fallbackPalettes(false)
            }
            val options = presets.map { it.first to "${it.second}(${it.first})" }
            if (acoustic) state.acousticPaletteOptions = options else state.paletteOptions = options
            val current = withContext(Dispatchers.IO) {
                AcousticPreview.readPalette(dev, acoustic)
            }
            if (current != null) {
                state.selectedPaletteRefNo = current.refNo
                state.paletteInverted = current.inverted.toInt() != 0
                state.paletteAlpha = current.alpha.coerceIn(0, 100)
            } else if (presets.isNotEmpty()) {
                state.selectedPaletteRefNo = presets.first().first
            }
            state.appendApiResult(strings.getPalette("count=${presets.size}, ref=${state.selectedPaletteRefNo}"))
        }
    }

    fun applyPalette() {
        val dev = state.currentDevice
        if (dev == null) {
            state.appendApiResult(strings.connectDeviceFirst)
            return
        }
        scope.launch {
            val acoustic = dev.isAcousticDevice()
            val code = withContext(Dispatchers.IO) {
                AcousticPreview.applyPalette(
                    dev,
                    acoustic,
                    state.selectedPaletteRefNo,
                    state.paletteInverted,
                    state.paletteAlpha
                )
            }
            val detail = if (acoustic) {
                "code=$code, ref=${state.selectedPaletteRefNo}, alpha=${state.paletteAlpha}"
            } else {
                "code=$code, ref=${state.selectedPaletteRefNo}, inverted=${state.paletteInverted}"
            }
            state.appendApiResult(strings.applyPalette(detail))
        }
    }

    fun runBatchTest() {
        if (state.isBatchTesting) return
        val dev = state.currentDevice ?: return
        state.isBatchTesting = true
        scope.launch {
            state.apiResultText = strings.batchTestStart
            val (passCount, totalCount) = runBatchApiTest(dev, strings, frameProcessor) { name, ok, detail ->
                state.appendApiResult("${if (ok) "PASS" else "FAIL"} | $name | $detail")
            }
            val header = if (passCount == totalCount) {
                strings.batchTestPass(passCount, totalCount)
            } else {
                strings.batchTestFail(passCount, totalCount)
            }
            state.appendApiResult(header)
            state.isBatchTesting = false
        }
    }

    LaunchedEffect(state.language) {
        frameProcessor.setUseChinese(state.language == AppLanguage.Chinese)
    }

    LaunchedEffect(usbPermissionReady) {
        if (!usbPermissionReady) return@LaunchedEffect
        state.uvcSdkVersion = UVCManager.getSDKVersion().getOrNull()
        state.fileSdkVersion = withContext(Dispatchers.IO) {
            frameProcessor.getFileSdkVersion()
        }
        state.deviceCount = UVCManager.getUVCList(usbManager).size
    }

    // 连上设备后按设备类型读取预置调色板。声像不使用热像的长列表。
    LaunchedEffect(state.currentDevice) {
        if (state.currentDevice != null) getPalette()
    }

    // 断开设备时清除预览
    LaunchedEffect(state.currentDevice) {
        if (state.currentDevice == null) {
            state.clearPreview()
            state.isStreaming = false
            state.streamError = null
        }
    }

    // 设备拔出 / 系统设备列表变化：当前连接已不在线时立即断开清理（解决拔出后界面残留、再插设备无法刷新的问题）
    LaunchedEffect(onlineDeviceNames) {
        val dev = state.currentDevice ?: return@LaunchedEffect
        if (onlineDeviceNames.isNotEmpty() && dev.path !in onlineDeviceNames) {
            state.appendApiResult(strings.deviceRemoved)
            disconnectDevice()
        }
    }

    // 预览中：定时检测是否超过一定时间未收到帧（帧中断）
    LaunchedEffect(state.isStreaming) {
        if (!state.isStreaming) return@LaunchedEffect
        val timeoutMs = 3000L
        val checkIntervalMs = 1000L
        while (state.isStreaming) {
            delay(checkIntervalMs)
            if (!state.isStreaming) break
            val now = System.currentTimeMillis()
            if (state.lastFrameTimeMs > 0L && (now - state.lastFrameTimeMs) > timeoutMs) {
                val message = strings.streamTimeout(timeoutMs / 1000)
                state.streamError = message
                state.appendApiResult(message)
                releaseStream()
                state.isStreaming = false
                state.clearPreview()
                break
            }
        }
    }

    fun requestUsbPermissionsFromUi() {
        usbManager.deviceList.values.forEach { device ->
            if (!usbManager.hasPermission(device)) {
                onRequestUsbPermission(device)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        // ── 主屏：全屏预览 + HUD + Dock ──
        HomeContent(
            state = state,
            strings = strings,
            accent = accent,
            usbPermissionReady = usbPermissionReady,
            usbPermissionDeniedHint = usbPermissionDeniedHint,
            onRequestPermission = { requestUsbPermissionsFromUi() },
            onEnterDevicePage = {
                onEnterDevicePage()
                currentPage = DemoPage.Device
            },
            onTogglePreview = { if (state.isStreaming) stopPreview() else startPreview() },
            onOpenPalette = { showPaletteSheet = true },
            onOpenPage = { currentPage = it },
            onConnect = { connectFirstDevice() },
            language = state.language,
            onLanguageChange = { state.language = it },
            modifier = Modifier.fillMaxSize()
        )

        // ── 二级页面：右侧滑入覆盖 ──
        AnimatedVisibility(
            visible = currentPage == DemoPage.Device,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut()
        ) {
            SubPageScaffold(
                title = strings.tabDeviceInfo,
                accent = accent,
                language = state.language,
                onLanguageChange = { state.language = it },
                onBack = { currentPage = null }
            ) {
                DeviceScreen(
                    state = state,
                    strings = strings,
                    accent = accent,
                    onRefreshInfo = { refreshDeviceInfo() },
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)
                )
            }
        }
        AnimatedVisibility(
            visible = currentPage == DemoPage.Control,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut()
        ) {
            SubPageScaffold(
                title = strings.tabDeviceControl,
                accent = accent,
                language = state.language,
                onLanguageChange = { state.language = it },
                onBack = { currentPage = null }
            ) {
                ControlScreen(
                    state = state,
                    strings = strings,
                    frameProcessor = frameProcessor,
                    onRunCommand = { name, block -> runDeviceCommand(name, block) },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        AnimatedVisibility(
            visible = currentPage == DemoPage.Log,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut()
        ) {
            SubPageScaffold(
                title = strings.tabLog,
                accent = accent,
                language = state.language,
                onLanguageChange = { state.language = it },
                onBack = { currentPage = null }
            ) {
                LogScreen(
                    state = state,
                    strings = strings,
                    accent = accent,
                    onRunBatchTest = { runBatchTest() },
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)
                )
            }
        }
    }

    // ── 调色板快切条 ──
    if (showPaletteSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPaletteSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            PaletteSheetContent(
                state = state,
                strings = strings,
                accent = accent,
                onGetPalette = { getPalette() },
                onSetPalette = {
                    applyPalette()
                    showPaletteSheet = false
                }
            )
        }
    }
}

/**
 * 主屏内容：黑底铺满，控件与视频分区摆放互不遮挡（对齐设计稿并适配真机 inset）。
 * 垂直结构：状态栏+HUD 固定区 → 视频安全区(weight) → 帧信息条(无内容时零高) → Dock 固定区。
 */
@Composable
private fun HomeContent(
    state: UvcUiState,
    strings: AppStrings,
    accent: Color,
    usbPermissionReady: Boolean,
    usbPermissionDeniedHint: Boolean,
    onRequestPermission: () -> Unit,
    onEnterDevicePage: () -> Unit,
    onTogglePreview: () -> Unit,
    onOpenPalette: () -> Unit,
    onOpenPage: (DemoPage) -> Unit,
    onConnect: () -> Unit,
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    val connected = state.currentDevice != null
    Box(modifier = modifier.background(Color.Black)) {
        // ── 垂直安全区：视频只占中间区域，不与 HUD / 帧信息条 / Dock 重叠 ──
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // HUD 固定区
            Spacer(modifier = Modifier.height(56.dp))
            // 视频安全区
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                PreviewLayer(
                    bitmap = state.previewBitmap,
                    isAcoustic = state.isAcoustic,
                    centerTemp = state.centerMarkerTemp,
                    isStreaming = state.isStreaming,
                    modifier = Modifier.fillMaxSize()
                )
                // 暂停提示（已连接但未开流）
                if (connected && !state.isStreaming) {
                    Text(
                        text = strings.pauseHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }
            // 帧信息条（无错误且无帧文本时整块不组合，高度为 0）
            FrameInfoBar(
                streamError = state.streamError,
                frameText = state.thermalFrameText,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
            // Dock 固定区
            Spacer(modifier = Modifier.height(104.dp))
        }

        // ── 顶部 HUD（悬浮在固定区上） ──
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val pillText = when {
                !usbPermissionReady -> strings.hudAwaitingUsb
                connected && state.isAcoustic -> strings.hudStatusAcoustic
                connected -> strings.hudStatusThermal
                else -> strings.deviceNotConnected
            }
            val ledColor = when {
                !usbPermissionReady -> WarnAmber
                connected -> if (state.isAcoustic) accent else OkGreen
                else -> FaintText
            }
            HudPill(text = pillText, ledColor = ledColor)

            Spacer(modifier = Modifier.weight(1f))

            // 中心温度 / 峰值声压（仅流中有数据时）
            val hudValue: String? = when {
                state.isAcoustic -> state.acousticMaxDb?.let { "${formatAcousticFloat(it)} dB" }
                else -> state.centerMarkerTemp?.let { String.format(java.util.Locale.US, "%.2f°C", it) }
            }
            val hudLabel = if (state.isAcoustic) strings.peakLabel else strings.centerLabel
            if (state.isStreaming && hudValue != null) {
                Column(
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = hudValue,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            color = if (state.isAcoustic) Color(0xFF5EEAD4) else Color(0xFFFFD84D)
                        )
                    )
                    Text(
                        text = hudLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
            }

            // 语言切换
            LanguageMenu(language = language, onLanguageChange = onLanguageChange)
        }

        // ── 空状态（全屏覆盖，黑底引导） ──
        if (!usbPermissionReady) {
            PreviewEmptyUnauthorized(
                strings = strings,
                accent = accent,
                permissionDeniedHint = usbPermissionDeniedHint,
                onRequestPermission = onRequestPermission,
                onEnterDevicePage = onEnterDevicePage,
                modifier = Modifier.fillMaxSize()
            )
        } else if (!connected) {
            PreviewEmptyConnect(
                strings = strings,
                accent = accent,
                onConnect = onConnect,
                onOpenDevicePage = { onOpenPage(DemoPage.Device) },
                modifier = Modifier.fillMaxSize()
            )
        }

        // ── 底部 Dock（真正贴底：仅自身垫导航栏 inset + 16dp） ──
        DockBar(
            state = state,
            strings = strings,
            accent = accent,
            enabled = usbPermissionReady,
            onTogglePreview = onTogglePreview,
            onOpenPalette = onOpenPalette,
            onOpenPage = onOpenPage,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

/** 底部悬浮 Dock：预览主钮 + 调色板 / 设备 / 设置 / 日志。 */
@Composable
private fun DockBar(
    state: UvcUiState,
    strings: AppStrings,
    accent: Color,
    enabled: Boolean,
    onTogglePreview: () -> Unit,
    onOpenPalette: () -> Unit,
    onOpenPage: (DemoPage) -> Unit,
    modifier: Modifier = Modifier
) {
    val connected = state.currentDevice != null
    val streaming = state.isStreaming
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .navigationBarsPadding()
            .padding(bottom = 16.dp)
            .background(Color.White.copy(alpha = 0.96f), RoundedCornerShape(26.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        DockButton(
            label = if (streaming) strings.stopDockLabel else strings.previewDockLabel,
            enabled = enabled && connected,
            main = true,
            accent = accent,
            iconTint = Color.White,
            iconResId = if (streaming) R.drawable.ic_stop else R.drawable.ic_play,
            onClick = onTogglePreview
        )
        DockButton(
            label = strings.tabPalette,
            enabled = enabled && connected,
            accent = accent,
            iconTint = if (connected) MaterialTheme.colorScheme.onSurfaceVariant else FaintText,
            iconResId = R.drawable.ic_palette,
            onClick = onOpenPalette
        )
        DockButton(
            label = strings.navDevice,
            enabled = enabled,
            accent = accent,
            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
            iconResId = R.drawable.ic_link,
            onClick = { onOpenPage(DemoPage.Device) }
        )
        DockButton(
            label = strings.settingsTitle,
            enabled = enabled && connected,
            accent = accent,
            iconTint = if (connected) MaterialTheme.colorScheme.onSurfaceVariant else FaintText,
            iconResId = R.drawable.ic_tune,
            onClick = { onOpenPage(DemoPage.Control) }
        )
        DockButton(
            label = strings.tabLog,
            enabled = enabled,
            accent = accent,
            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
            iconResId = R.drawable.ic_terminal,
            onClick = { onOpenPage(DemoPage.Log) }
        )
    }
}

/** HUD 玻璃胶囊：LED 状态点 + 文本。 */
@Composable
internal fun HudPill(
    text: String,
    ledColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
            .padding(horizontal = 13.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(ledColor, CircleShape)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White
        )
    }
}

/** HUD 语言切换按钮 + 下拉菜单。 */
@Composable
private fun LanguageMenu(
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(12.dp),
            color = Color.Black.copy(alpha = 0.35f),
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_globe),
                    contentDescription = language.label,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            AppLanguage.values().forEach { item ->
                DropdownMenuItem(
                    text = { Text(item.label, style = MaterialTheme.typography.bodyMedium) },
                    onClick = {
                        onLanguageChange(item)
                        expanded = false
                    }
                )
            }
        }
    }
}

/** 二级页面骨架：顶部返回栏 + 内容。 */
@Composable
private fun SubPageScaffold(
    title: String,
    accent: Color,
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CloudBg)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                onClick = onBack,
                shape = MaterialTheme.shapes.medium,
                color = Color.White,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize),
                modifier = Modifier.weight(1f)
            )
            LanguageMenu(
                language = language,
                onLanguageChange = {
                    onLanguageChange(it)
                }
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        ) {
            content()
        }
    }
}
