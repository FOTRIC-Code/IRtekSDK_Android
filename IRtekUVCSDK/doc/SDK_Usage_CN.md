# IRtekUVCSDK 接口使用说明

> English version: [SDK_Usage_EN.md](SDK_Usage_EN.md)
> 适用版本：SDK 2.0.0（调用 `uvc_get_sdk_version()` 查询）
> 头文件：`IRtekUVCSDK.h`（客户交付版由 `builder/filter_header.ps1` 生成，不含生产接口）
> 本文内容均按 SDK 源码实现逐一核实整理（2026-12）；取流帧元数据的字节级布局另见 [RawStreamStructs.md](RawStreamStructs.md)，成像管线背景见 [成像与出图.md](成像与出图.md)。

---

## 1. 概述

- **适用设备**：热像设备（`THERMAL`）与声像设备（`ACOUSTIC`），通过 `uvc_get_device_type()` 区分。
- **支持平台**：Windows / Android / Linux。
- **语言要求**：头文件使用了 `enum class`，**仅支持 C++**（接口本身为 `extern "C"` 导出）。
- **两种设备的根本差异**：热像设备的图像渲染在 SDK 内部完成（调色板/增益/告警都是 SDK 本地参数）；声像设备由 SDK 拉取厂商复合流后本地渲染云图。两者的取流方式和出图接口均不同，见第 8、9 节。

## 2. 快速上手

标准调用流程（必须按顺序）：

```cpp
#include "IRtekUVCSDK.h"

// 1. 初始化（必须最先调用，重复调用返回 OK）
uvc_sdk_init();

// 2. 枚举设备
uvc_device list[8];
USHORT total = 0;
uvc_get_uvc_list(list, 8, &total);          // total 为设备总数，可能大于 8（截断，见 6.1）

// 3. 登录设备（多台同型号必须用路径登录）
HANDLE h = nullptr;
uvc_login_by_path(list[0].path, strlen((char*)list[0].path), &h);

// 4. 查询视频流（热像设备需要；声像设备不需要）
uvc_frame_info frames[8];
USHORT frame_total = 0;
uvc_get_frame_list(h, frames, 8, &frame_total);

// 5. 启动取流（帧在回调中送达，注意缓冲随时被覆盖）
uvc_set_stream_callback(h, &frames[0], OnFrame);   // 热像：选流；声像：传 nullptr

// 6. 出图（在收到帧后，用回调里的帧数据渲染）
uvc_frame_data image;
BYTE buf[320 * 240 * 4];
image.data = buf;
image.length = sizeof(buf);
uvc_enum_color_space_type cs = uvc_enum_color_space_type::RGBA;
uvc_thermal_image_info info = { sizeof(info) };
uvc_get_thermal_image_from_frame(h, &frame, &cs, &image, &info);

// 7. 停流
uvc_set_stream_callback(h, nullptr, nullptr);

// 8. 注销并释放（必须最后调用）
uvc_logout(&h);      // 成功后 h 被置为 nullptr
uvc_sdk_cleanup();
```

## 3. 线程模型

| 事项 | 说明 |
| --- | --- |
| 内部线程 | SDK 自建 USB 热插拔监听线程和取流线程 |
| 帧回调 | 在 **SDK 取流线程**触发，每帧一次；不要做耗时阻塞处理 |
| 热插拔回调 | 在 **SDK 内部线程**触发 |
| 回调内禁调 | 帧回调内**禁止**调用 `uvc_set_stream_callback` / `uvc_logout` / `uvc_sdk_cleanup`，SDK 会检测并返回失败 |
| 其余接口 | 内部有互斥保护，可多线程调用 |

## 4. 内存与生命周期约定

- 所有结构体与缓冲区**由调用方分配、调用方释放**，SDK 只写入，不释放调用方内存。
- **帧回调中的 `frame->data` 指向 SDK 内部复用缓冲**，回调返回后随时可能被下一帧覆盖——需要保留数据必须在回调内自行拷贝。
- `uvc_thermal_image_info` / `uvc_acoustic_image_info` 的 `size` 字段是容量协商：输入传调用方缓冲容量（至少 `sizeof(UINT32)`），输出为 SDK 当前结构体大小（向前兼容预留）。

## 5. 字符串与路径约定

- 结构体中的字符串字段均为 **UTF-8、以 `'\0'` 结尾**，解析时按 `'\0'` 截断；未填充区域的值未定义，**建议先把结构体清零再传入**。
- 输入的路径类参数（固件文件路径等）按**长度字节数**读取，无需 `'\0'` 结尾。
- 路径长度字段类型为 `USHORT`（上限 65535 字节）。

## 6. 设备枚举与登录

### 6.1 uvc_get_uvc_list 的截断语义（注意）

```cpp
INT32 uvc_get_uvc_list(uvc_device* device_list, USHORT length, USHORT* out_length);
```

- `device_list` 为调用方数组，`length` 为容量（元素个数），**不允许传 NULL**。
- `*out_length` 输出的是**当前设备总数**（不是填充数）；仅前 `min(length, *out_length)` 个被填充。
- ⚠️ 当 `*out_length > length` 表示有截断，调用方必须比较两者，必要时扩大数组重试，不要直接按 `*out_length` 读数组。
- `uvc_get_frame_list` 的截断语义与此相同。

### 6.2 登录方式选择

| 接口 | 适用场景 |
| --- | --- |
| `uvc_login(vid, pid, &h)` | 只有一台匹配设备时最简单；**多台同型号只会登录第一台** |
| `uvc_login_by_path(path, len, &h)` | 多台同型号设备；`path` 取自 `uvc_device.path`，`len` 为路径字节数 |
| `uvc_login_by_fd(fd, &h)` | 仅 Android：传入 Java 层 UsbDeviceConnection 的文件描述符 |

### 6.3 热插拔回调

```cpp
uvc_set_hotplug_callback(on_uvc_found_cb cb);
```

- `found = true` 设备接入，`false` 设备移除。
- ⚠️ **不支持注销**：`cb` 传 NULL 返回 `UVC_EC_INVALID_PARAM`。
- 需在 `uvc_sdk_init()` 之后调用。

## 7. 返回值与错误码

所有接口返回 `uvc_enum_error_code`：

| 值 | 含义 |
| --- | --- |
| `UVC_EC_OK`(0) | 成功 |
| `UVC_EC_FAIL`(-1) | 通用失败（通信失败、设备返回错误等） |
| `UVC_EC_MEMORY`(-2) | 内存分配失败 |
| `UVC_EC_NULL_POINTER`(-3) | 空指针 |
| `UVC_EC_INVALID_PARAM`(-4) | 参数非法（取值越界、长度为 0、句柄无效、索引不存在等） |
| `UVC_EC_NOT_SUPPORTED`(-5) | 当前设备不支持该功能（如声像设备调热像接口） |
| `UVC_EC_NOT_INITIALIZED`(-6) | SDK 未初始化，先调用 `uvc_sdk_init()` |

## 8. 取流（重点：两种设备格式不同）

### 8.1 热像设备

- `frame` **必须**传 `uvc_get_frame_list` 返回的某一项，传 nullptr 启流失败。
- 回调帧是 **16 位小端 AD 原始平面**：

```
|←- width * (height-4) 个 ushort：热像 AD 图像 -→|←- 末尾 4 行：帧元数据 -→|
```

- 例：流为 `320 x 244` 时，图像区为前 `320 x 240` 个 `ushort`，最后 `320 x 4 x 2 = 2560` 字节为元数据（含 LUT 表、挡片状态、帧号、时间戳等，字节布局见 [RawStreamStructs.md](RawStreamStructs.md)）。
- ⚠️ 元数据中 `shutterState == 1` 表示正在打挡片（挡片关），该帧**不应刷新图像和测温**；`shutterState == 0` 表示稳定帧（挡片开）。
- 回调帧直接交给 `uvc_get_thermal_image_from_frame()` 出图即可（见 9.1）。

### 8.2 声像设备

- **不支持选择普通 UVC 流**：`frame` 参数被忽略（建议传 nullptr），SDK 固定拉取 FF/51 厂商复合流。`uvc_get_frame_list` 列出的是可见光普通 UVC 流，直接取它拿不到声像数据。
- 回调**原样返回已组帧的复合数据**（不做调色板、频谱、声压级合成）：

| 区域 | 位置 | 内容 |
| --- | --- | --- |
| 可见光图像 | `data[0 .. width*height*3)` | **BGR**，3 字节/像素，可直接显示 |
| 声像原始声压平面 | `raw_offset` 起，`raw_width x raw_height` 个 16 位值 | 声像 SPL 数据 |
| 频谱数据区 | `spectrum_offset` 起 | 频谱数据 |

- 回调中 `width`/`height` 为**可见光分辨率**，`length` 为复合帧总字节数。
- ⚠️ `raw_offset` / `spectrum_offset` 等布局参数由 SDK 内部从设备查询，**当前没有公开接口可获取**：自解析复合帧只建议使用首段可见光 BGR；声像部分请交给 `uvc_get_acoustic_image_from_frame()` 渲染（见 9.2）。

### 8.3 uvc_frame_info.format 字段取值

`format` 为 UVC 四字符码转成的字符串（`'\0'` 结尾），可能的值：

`YUY2` `UYVY` `VYUY` `YVYU` `NV12` `I420` `YV12` `MJPEG` `H264` `AVC1` `RGB24` `RGB565`，无法识别的格式为 `UNKNOWN`。

## 9. 出图

两个出图接口共用一套容量约定：

- `frame`：取流回调收到的帧数据（data/length/width/height 原样传入）。
- `image`：**调用方分配** `data` 与 `length`（`length` 为容量字节数），成功后 SDK 写入实际 `length/width/height`。容量不足返回 `UVC_EC_INVALID_PARAM`。
- `type`：输出颜色空间——`BGR` 3 字节/像素（字节序 B、G、R）；`RGBA` 4 字节/像素（字节序 R、G、B、A，A 恒为 255）。
- `info`：可传 NULL；传入时 `size` 为容量协商字段（见第 4 节）。

### 9.1 热像：uvc_get_thermal_image_from_frame

```
输出字节数 = 输出宽 × 输出高 × (BGR ? 3 : 4)
输出宽高   = frame.width × (frame.height - 4)      （末尾 4 行元数据不参与成像）
超分开启时 = 输出宽高 × 2                            （容量必须按放大后尺寸预留）
```

- 开启超分（`uvc_set_thermal_sr`）后输出尺寸翻倍，**容量按原始尺寸分配会直接返回 INVALID_PARAM**。
- `info`（`uvc_thermal_image_info`）返回本帧**实际生效**的增益窗口；AUTO 模式下该值由渲染决定。

### 9.2 声像：uvc_get_acoustic_image_from_frame

- 输入为 FF/51 复合帧（见 8.2），输出为**可见光分辨率**下的 BGR/RGBA 图像（云图与可见光按调色板 `alpha` 比例混合）。
- `info`（`uvc_acoustic_image_info`）返回本帧实际生效的声压级范围与声源极值点（最多 3 个，坐标已映射到输出图像）。

## 10. 热像成像参数（SDK 本地出图参数，不下发设备）

> 本节参数只影响 `uvc_get_thermal_image_from_frame` 的渲染结果，不会写入设备。默认值：铁红调色板、AUTO 增益、无告警、对比度/亮度 50。

### 10.1 调色板（`uvc_thermal_palette` / `uvc_thermal_palette_v2` / `uvc_acoustic_palette`）

| 结构体 | 适用域 | 字段说明 |
| --- | --- | --- |
| `uvc_thermal_palette` | 热像 | `ref_no`（`1..16` 或 `0xFF`）、`colors[256]`（`R<<24 \| G<<16 \| B<<8`）、`inverted`（`0/1`，仅影响出图副本，不改写 `colors`） |
| `uvc_thermal_palette_v2` | 热像 | `ref_no`、`src_colors[256]`（未翻转原表）、`dest_colors[256]`（叠加翻转、亮度/对比度、色彩分布及报警高亮后的色带，索引 0=低温端、255=高温端）、`inverted`（`0/1`） |
| `uvc_acoustic_palette` | 声像 | `ref_no`（`1..3` 或 `0xFF`）、`colors[256]`（`R<<24 \| G<<16 \| B<<8`）、`alpha`（混合比例 `0~100`） |

> `uvc_get_thermal_palette_v2` 在尚未出图时仍可调用（`AUTO` 窗口回退 `[0, 65535]`，`T_TWB` 回退线性映射）。

预设调色板查询（`uvc_get_thermal_preset_palettes` / 声像同名接口）：

```cpp
uvc_preset_palettes pp;
pp.palettes = nullptr;  pp.count = 0;
uvc_get_thermal_preset_palettes(h, &pp);        // 第一次：只查总数 → pp.count
pp.palettes = new uvc_preset_palette[pp.count];
uvc_get_thermal_preset_palettes(h, &pp);        // 第二次：填充列表
```

`count` 输入容量、输出总数；容量不足时按容量截断并**仍返回 OK**（与 `uvc_get_uvc_list` 不同，无总数超出提示之外的风险，但同样要传够容量才能拿到完整列表）。

### 10.2 增益窗口（uvc_thermal_gain，单位均为 AD 值 0~65535）

| 模式 | 行为 |
| --- | --- |
| `FIXED`(1) | 手动窗口：`fixed_span=0` 时窗口为 `[min, max]`（要求 `max > min`）；`fixed_span=1` 时窗口为 `[max-span, max]`（要求 `span ≤ max`，`span ≥ 1`） |
| `AUTO`(2) | 自动窗口：按画面 AD 分布自适应，`min/max` 不生效；出图后 `uvc_get_thermal_gain()` 返回**实际生效窗口**（首次出图前返回配置值） |
| `TOUCH`(3) | 手动窗口（当前实现行为与 FIXED 相同） |

- `fixed_span` 仅接受 0/1；非法组合（如 `fixed_span=0` 且 `max ≤ min`）返回 `UVC_EC_INVALID_PARAM`。

### 10.3 灰度-色标映射（uvc_enum_color_dist_type）

| 值 | 行为 |
| --- | --- |
| `T_TWB`(1) | 直方图均衡：按本帧 AD 分布自适应拉伸，画面细节更均匀 |
| `TEMP_LINEAR`(2) | 线性映射：按增益窗口 `[min, max]` 线性拉伸 |
| `AD_LINEAR`(3) | 线性映射（当前实现与 TEMP_LINEAR 处理相同） |

### 10.4 告警（uvc_alarm）

| 类型 | 行为 |
| --- | --- |
| `NORMAL`(0) | 关闭告警，其余字段忽略 |
| `BELOW`(1) | 低于 `min` 的像素告警 |
| `ABOVE`(2) | 高于 `max` 的像素告警 |
| `BETWEEN`(3) | `[min, max]` 区间内的像素告警 |
| `MIX_PALETTE`(4) | `[min, max]` 区间内的像素与调色板混合显示 |
| `OUTSIDE`(5) | `[min, max]` 区间外的像素告警 |

- `custom`：0 = 使用内置告警色；1 = 使用 `color` 字段，格式 **ARGB**：`A<<24 | R<<16 | G<<8 | B`。
- 约束：`custom` 仅接受 0/1；非 NORMAL 模式要求 `max > min`（AD 值 0~65535）。

### 10.5 图像参数（uvc_image_params）

`contrast` / `brightness`：0~100，默认 50；`dde_enable`：0/1，默认 0；`dde_value`：0~100，默认 50。

## 11. 声像成像参数

### 11.1 声压级色标（uvc_acoustic_db_scale）

| 字段 | 说明 |
| --- | --- |
| `mode` | `AUTO_MONO`(1) 单声源（自动色标）/ `AUTO_MULTI`(2) 多声源（自动色标）/ `FIXED`(3) 固定色标 / `AUTO_HOLO`(4) 全息（自动色标），默认单声源 |
| `max` / `min` | 声压级色标上/下限，单位 dB，取值范围 -100~1000 |
| `fixed_span` | 仅接受 0/1；1 = 色标为 `[max-span, max]`，默认 0 |
| `span` | 固定色标跨度，单位 dB，取值 0.1~100（`fixed_span=1` 时生效） |
| `sensitivity` | 灵敏度，取值 0~10 |
| `source_size` | 声源尺寸，单位像素 |
| `limit` | 声压下限，单位 dB（低于该值的区域不参与成像） |

`uvc_get_acoustic_db_scale()` 返回最近一次出图的实际生效值（`FIXED` 模式首次出图前返回配置值）。

### 11.2 声像聚焦模式（uvc_acoustic_focus_mode）

| 字段 | 说明 |
| --- | --- |
| `enabled` | 0/1；1 = 只在画面中心圆内统计声源与成像，默认 0 |
| `scope` | 聚焦范围，取值 0.1~1.0，默认 0.5（聚焦圆直径占画面短边比例） |

### 11.3 声像调色板

与热像调色板同构，`alpha` 字段生效：可见光与云图的混合比例 0~100。

### 11.4 声像出图与纯声压云图

- `uvc_get_acoustic_image_from_frame`：输出可见光与云图的混合图（`RGBA` 的 A 固定为 255）；开启聚焦且 `alpha > 0` 时在圆外绘制 `#33FFFFFF` 白罩，并施加亮度/对比度/DDE。
- `uvc_get_spl_image_from_frame`：参数与上一致，仅输出声压云图，**不叠加可见光、不绘制聚焦白罩、不施加亮度/对比度/DDE**。`RGBA` 无云图及聚焦圆外为全透明 `(0,0,0,0)`，云图区域为直通色 `(R,G,B,A)`；适合客户端做数码变焦时将可见光、透明云图与 UI 矢量聚焦遮罩分层叠加。

## 12. 热像设备设置（下发设备）

| 接口 | 说明 |
| --- | --- |
| `uvc_thermal_calibrate` | 手动触发一次挡片校正 |
| `uvc_get/set_thermal_shutter_mode` | 挡片模式：`AUTOMATIC`(0) 自动 / `MANUAL`(1) 手动 |
| `uvc_get/set_thermal_shutter_time` | 自动挡片校正周期，单位分钟 |
| `uvc_get/set_thermal_range` | 测温量程切换（`range_id` 来自 `uvc_get_lens_info` 的量程列表） |
| `uvc_get_thermal_lut` | 当前量程 LUT 标定表：`ad`/`t` 数组一一对应，**有效点数为 `lut_count`（上限 64）**，`t` 单位开氏度 |
| `uvc_get/set_thermal_params` | 测温参数：发射率（默认 1.0）、距离（默认 1.0 米）、反射/环境温度（默认 293.15 K）、相对湿度（默认 0.5） |
| `uvc_set_thermal_dpc` | 下发坏点表，数组上限 64 个 |
| `uvc_get/set_thermal_sr` | 超分模式：开启后出图分辨率放大 2 倍（见 9.1） |
| `uvc_get/set_image_params` | 图像参数（见 10.5，同时影响出图） |
| `uvc_get/set_image_flip` | 翻转：不翻/上下/左右/中心 |
| `uvc_get_thermal_resolution` | 探测器分辨率（默认 320x240） |

## 13. 声像设备设置

| 接口 | 说明 |
| --- | --- |
| `uvc_get_acoustic_sensor_info` | 传感器固件版本、序列号、采样率（Hz）、麦克风通道数、检测频率范围 |
| `uvc_get/set_acoustic_freq_range` | 检测频率范围，单位 Hz，取值 0~1000000，默认 5000~100000 |
| `uvc_get_acoustic_resolution` | 声像分辨率 |
| `uvc_get/set_acoustic_db_scale` | 声压级色标（见 11.1） |
| `uvc_get/set_acoustic_focus_mode` | 声像聚焦模式（见 11.2） |
| `uvc_get/set_acoustic_palette` | 声像调色板（`alpha` 为混合比例） |
| `uvc_get_acoustic_image_from_frame` | 声像混合出图 |
| `uvc_get_spl_image_from_frame` | 纯声压云图出图（不叠加可见光与白罩，见 11.4） |

## 14. 设备管理与升级

- `uvc_get_device_info` / `uvc_get_lens_info`：设备与镜头信息（型号、序列号、焦距、视场角、量程列表等）。不支持的设备返回 `UVC_EC_NOT_SUPPORTED`。
- `uvc_device_restart`（重启）/ `uvc_device_reset`（重置）：注意与 `uvc_sdk_cleanup` 区分——这两个作用于**设备**。
- **固件升级流程**：

```cpp
uvc_device_upgrade(h, path, path_len);       // path 为本地固件文件路径
while (等待) {
    uvc_get_upgrade_state(h, &state);        // 轮询状态
    if (state == DONE) break;                // 写入完成，设备即将自动复位
    if (state == FAILED) break;              // 验签/写入失败
}
```

| 状态 | 含义 |
| --- | --- |
| `IDLE`(0) | 无升级任务 |
| `RECEIVING`(1) | 设备正在接收固件包 |
| `STAGED`(2) | 包已落盘并完成验签，等待写入 |
| `FLASHING`(3) | 正在写入 RTOS 分区（可能持续十几到几十秒，勿断电） |
| `DONE`(4) | 写入完成，设备即将自动复位 |
| `FAILED`(5) | 升级失败（验签失败 / 写入失败等） |

## 15. 注意事项汇总

1. **截断语义**：`uvc_get_uvc_list` / `uvc_get_frame_list` 的 `*out_length` 返回的是**总数**而非填充数，必须与容量 `length` 比较后再读数组。
2. **帧回调缓冲**：回调返回后 `frame->data` 随时被覆盖，需保留必须当场拷贝。
3. **回调内禁调**：帧回调内禁止 `uvc_set_stream_callback` / `uvc_logout` / `uvc_sdk_cleanup`。
4. **热插拔回调无法注销**：只能设置，不能清空。
5. **声像取流**：`frame` 参数无效，固定拉 FF/51 复合流；复合帧的声像区布局没有公开接口，自解析只用可见光 BGR 段。
6. **热像出图容量**：开启超分后输出尺寸 ×2，缓冲区必须按放大后尺寸分配。
7. **挡片帧跳过**：热像帧元数据 `shutterState == 1` 时不刷新图像和测温，`shutterState == 0` 时正常显示（见 RawStreamStructs.md）。
8. **结构体先清零**：字符串字段未填充区域值未定义，传参前建议清零整个结构体。
9. **维护者备注**：`uvc_usb_device::iso_callback` 中的 `static frame_buf` 为函数级静态，多台设备并发取流存在串帧风险，改造时需改为设备实例成员。

