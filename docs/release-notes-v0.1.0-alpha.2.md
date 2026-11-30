# TV Home Kit v0.1.0-alpha.2

首个公开实验版：把真实家庭电视改造过程整理为企业/家庭源码、Agent Skill、安装诊断和恢复工具。

## 下载

- 企业起步版：tv-home-kit-company.apk。
- 家庭实验版：tv-home-kit-family.apk 与 tv-home-kit-family-guard.apk，必须配套安装。
- 操作工具：tv-home-kit-tools.zip，同时下载bundle.json和SHA256SUMS。
- Agent Skill：tv-home-customizer-skill.zip。
- 开发者使用GitHub按tag生成的Source code。

## 本版修复

成人和长辈输入原密码解锁后，不限观看时长，不自动待机。返回、切换应用或同次开机的守护重连保留成人权限，主动锁定、关屏或完整重启会结束授权。儿童限时仍按原规则执行。

公开版守护使用 `org.tvhomekit.family.guard`，需要在目标电视的应用启动管理中验证后台运行能力。

## 验证与限制

14项模拟设备流程检查、31项生产计时/授权主机适配检查、51项纯策略检查通过；三个APK完成生产签名校验；Skill结构验证与独立场景评测完成。

**公开新包名/新签名APK尚未完成真机验收。** 私人样机结果仅供适配参考。家庭版是反应式无障碍守护，不是不可绕过的系统锁；系统广告工具只允许完整匹配的单一固件。投屏是本机已安装APP入口，不实现协议；信号源取决于系统标准入口；最初Logo不由普通首页APK保证替换。

现有安装签名不同应停止，不能通过卸载来“保留密码升级”。按quickstart与recovery文档准备恢复材料，完成真实遥控器、播放中到时、关屏/重启和恢复验收后再日常使用。

MIT许可。无家庭照片、儿童形象、私人调试日志、厂商二进制或签名私钥。
