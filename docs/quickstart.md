# 新手手册

会议室用户可以直接[选择 Logo 并下载自己的电视方案](https://hongze594-web.github.io/tv-home-kit/#company)。[WorkBuddy 企业版步骤](company-workbuddy.md)。下文适用于 v0.1.0-alpha.2 手动安装。

本版是实验版。首次建议在可恢复的闲置电视/盒子上试用；家庭强制限时尚不能向用户保证无法绕过。

## 1. 准备文件

从同一个Release下载：企业APK或家庭两个APK、工具ZIP、bundle.json、SHA256SUMS。把APK与bundle.json放在同一目录（如download），把工具ZIP解压为tv-home-kit-tools。

下载ADB：[Android SDK Platform Tools](https://developer.android.com/tools/releases/platform-tools)。安装Python3.10或更高。命令中的SERIAL换成 `adb devices` 列出的那一台设备；不要直接复制尖括号，也不扫描局域网。

macOS/Linux在下载目录运行 `shasum -a 256 文件名`；Windows PowerShell运行 `Get-FileHash 文件名 -Algorithm SHA256`，与SHA256SUMS对应行比较。校验值必须来自同一个可信发布页，下载来源不可信时只比对同目录文件并不能证明真实性。

## 2. 连接并检查

由电视所有者在系统支持的入口开启USB/网络调试。不同厂商入口不同，不用网上一串工厂代码盲试。若是旧式网络ADB，显式连接 `adb connect 你电视的IP:端口`；支持无线配对的设备按官方设置先pair。不要把调试端口映射到公网。

在工具包根目录：

```sh
python scripts/tvkit.py --serial SERIAL doctor --out .local/device.json
```

不知道命令在哪里执行时：Windows在解压文件夹地址栏输入powershell；macOS打开终端后输入 `cd `，把文件夹拖进去再回车。部分Mac用python3替代python。

## 3. 企业版首次安装

```sh
python scripts/tvkit.py --serial SERIAL install --edition company --bundle /你的/download --journal .local/install-company.json
```

脚本校验bundle中APK哈希；发现同包已存在会停下，不自动覆盖。安装后在电视“我的应用”打开 **TV Home Kit company**。

- 确定进入菜单，选择“更换Logo或封面”，从系统文件选择器选本地图片。
- 选择“配置投屏和会议应用”，从本机已有APP中选择；本项目不捆绑第三方投屏应用。
- 尝试HDMI/信号源按钮；若系统不支持标准入口，使用遥控器信号源键。
- 在系统允许时手动设置默认首页。部分电视不允许接管，不算安装失败，但必须记录无法自动进首页。
- 图片不变更最初厂商品牌Logo；这是应用打开后的封面。

## 4. 家庭版首次安装（仅已知固件实验）

```sh
python scripts/tvkit.py --serial SERIAL install --edition family --bundle /你的/download --journal .local/install-family.json
```

脚本只允许profile完整匹配的固件，并拒绝与旧私人原型同时安装。随后分别授予两个自己的包设置权限：

```sh
adb -s SERIAL shell pm grant org.tvhomekit.family android.permission.WRITE_SECURE_SETTINGS
adb -s SERIAL shell pm grant org.tvhomekit.family.guard android.permission.WRITE_SECURE_SETTINGS
adb -s SERIAL shell am start -n org.tvhomekit.family.guard/family.tv.GuardSetupActivity
```

这些权限用于把自己的无障碍守护与播放状态监听加入现有列表；不清空其他服务。若权限拒绝，停止，不绕过安装校验或提权。

在厂商的应用启动管理里给新守护允许自启动和后台保持；它若未出现，先正常重启再查看，不能因此保证有效。由家长在电视设置6次方向键密码。先确认守护持续运行，再按验收清单验证；守护不就绪时儿童入口应拒绝播放。出现原桌面可操作、期限重置或到时还在播，立即停止给儿童使用。

## 5. 可选：关闭系统广告与厂商屏保

```sh
python scripts/tvkit.py --serial SERIAL plan --out .local/ads-plan.json
```

打开JSON查看机型、变更范围与before原值。仅当can_apply=true且内容与你的设备相符才执行：

```sh
python scripts/tvkit.py --serial SERIAL apply-ads --plan .local/ads-plan.json --journal .local/ads-journal.json
```

不会自动重启。保存工作后正常重启，现场观察商品广告、厂商Logo、自有画面分别是否出现。脚本不移除视频APP内广告，也不自动替换最初Logo。未知固件只出诊断，不写入。

## 6. 恢复与完成

```sh
python scripts/tvkit.py --serial SERIAL restore-ads --journal .local/ads-journal.json
```

按[恢复手册](recovery.md)切回原首页、移除本项目自己的服务后，再考虑卸载。验收后在电视设置关闭调试；只运行adb disconnect不等于电视端停止监听。保存.local在自己电脑，不上传Issue。
