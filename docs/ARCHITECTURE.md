# 架构：协议层 / 车控层 / UI 层

目标：适配现代/起亚多款车型时，只新增车型档案与协议映射，
不改 UI、不改车控语义。任何一层都不能越级依赖下层细节。

```
UI 层        core / service / settings / cards / input / automation
               只认领域信号 SignalId、状态快照、车型档案 VehicleProfile
                  │  调用
车控层       vehicle/control  VehicleController
               业务语义：取反、档位循环、范围钳制、能力校验、快照组装
                  │  调用
协议层       vehicle/protocol  VehicleProtocol + hk/ 车型档案与映射
               通道翻译：VHAL vendor 属性 / 原厂服务 / 广播，
               原始值 <-> 领域归一化值换算（量程、反向、枚举对齐）
```

领域词汇在 `vehicle/api`：`SignalId`、`VehicleProfile`、`VehicleStates`。
三层都可依赖它，它不依赖任何一层。

## 各层职责

### UI 层
- 渲染与交互：桌面、全局栏、设置、控车卡片（`cards/`）、方控（`input/`）、自动化目录。
- 只通过 `VehicleController` 读状态、发命令；温度/风量/座椅档位范围、
  风向模式数、原厂应用包名一律取自 `VehicleProfile`，不写死车型数值。
- 自动化任务持久化的是领域信号 id（`SignalId.id`），换车型不失效。

### 车控层（vehicle/control）
- `VehicleController` 是唯一车辆入口：类型化快照
  （Hvac/Drive/Body/Seat/Adas）、类型化命令、通用信号读写。
- 业务语义在这里：开关取反、座椅档位循环、按档案钳制温度/风量、
  档案不支持的信号直接失败不下发、空调命令后回读。
- 不认识协议属性 ID，不认识 UI 控件。

### 协议层（vehicle/protocol）
- `VehicleProtocol` 接口：`read/write(SignalId)`，值已归一化
  （开关 0/1、档位 0..N、百分比、℃、kPa、km；不可用 -1）。
- `hk/HkProfiles`：现代/起亚车型档案库（能力与范围声明）。
- `ProfileRegistry`：车型指纹识别 + 按档案装配协议实现。
- `NullVehicleProtocol`：通道未接入占位，读恒不可用、写恒失败，
  上层降频/隐藏，绝不造假。真实通道接入后替换实现即可。
- `CameraProtocol`：可选直连取流能力，不支持时明确失败。

## 新增一款现代/起亚车型

1. 在 `hk/HkProfiles` 加一份 `VehicleProfile`：品牌、能量类型、
   空调温度/风量范围、风向模式数、座椅档位数、可读/可写信号集、
   原厂空调/设置/语音/360 入口（未知就留空，UI 自动降级）。
2. 在 `protocol/hk` 实现该车型的信号映射（属性 ID、原始值换算），
   或复用已有通道实现只换映射表。
3. 在 `ProfileRegistry` 加指纹识别规则（Build 指纹/系统属性，
   必须实车确认，不猜）。
4. UI 与车控层零改动；逐项实车验证信号后再把可写能力打开。

## 硬规则

- UI 代码里不出现协议字符串（属性名/ID）、车型数值常量、原厂包名。
- 读不到的信号返回不可用，UI 隐藏或提示，不造假数据。
- 控制类功能逐项实车验证后才在档案里声明可写，默认关闭。
- 倒车/360 触发时桌面与悬浮层必须让位。
