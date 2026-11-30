# GitHub布置与版本发布

仓库：`hongze594-web/tv-home-kit`，main保留可复现的最新源码。当前第一版tag：`v0.1.0-alpha.2`，必须勾选Pre-release。私人0.5/0.6/0.7不是公开版本，不伪造历史tag。

## 一个仓库，两个edition

- company：企业起步版，单APK、Logo/封面、标准信号源入口、本机APP快捷入口。
- family：实验家庭版，launcher+guard两APK、密码和持久计时。
- profiles：按精确型号/固件维护系统适配。
- skills：Agent执行流程与问题经验。

不要用两个长期分叉的分支分别维护公司/家庭；共用代码一处修复，通过构建参数出不同产物。正常开发用短期feature分支和PR；发布打tag，保留旧Release下载。

## 发布包

构建三个正式签名APK（不是debug key），用 `python scripts/bundle.py` 生成：三个APK、工具ZIP、Skill ZIP、bundle.json、SHA256SUMS。发布密钥不进仓库，维护者离线备份；同一应用升级要继续使用同一证书。

GitHub仓库页 → Releases → Draft a new release → 选择tag → 填已实现、未验证、适配机型、恢复方法 → 上传dist文件 → 勾Pre-release → Publish。源码ZIP由GitHub按tag自动提供。首次公开版本需在说明里明确没有公开APK真机验收，不能标Latest稳定版或通用版。

## 自动检查

GitHub Actions在push/PR执行Python假设备测试、Java计时/权限测试、三个未签名APK的编译。CI不接家庭电视、不读私钥、不自动发布Release。编译产物不能直接安装，正式下载只认Release里的签名包。

GitHub Pages可在Settings → Pages选择main分支的/docs，但本项目文档与简单下载页分开；若启用Pages，建议使用单独的Pages发布工作流把site目录上传，暂不自动开启。没有Pages时仓库README与Releases已经能完成下载和使用，不影响安装。

## 晋级标准

alpha：构建和自动测试通过，明确未验证项；beta：公开同签名APK至少在明确机型完成安装/恢复/全遥控器路径及真实播放限时；stable：覆盖多轮升级、长期后台存活、家庭日切/重启、企业投屏/HDMI和断电冷启。

新增机型不能只PR一个品牌名：需要完整固件、只读证据、恢复验证与脱敏验收表。不会因为增加一个profile就宣称通用。
