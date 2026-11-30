# 从源码构建

要求Python3.10+、JDK17、Android SDK platform android-33、Build Tools35.0.0。请从Android官方SDK Manager/Android Studio和可信JDK发行方安装，本构建脚本不自动下载安装器。

```sh
export JAVA_HOME=/你的/jdk17
export ANDROID_SDK_ROOT=/你的/android-sdk
python scripts/check.py
python scripts/build.py --edition company --debug-key
python scripts/build.py --edition family --debug-key
python scripts/build.py --edition family --guard --debug-key
```

Windows PowerShell使用 `$env:JAVA_HOME='C:\path\jdk17'`、`$env:ANDROID_SDK_ROOT='C:\path\sdk'`。构建脚本按系统查找.exe/.bat；Windows构建路径尚未在真实Windows机器验收。

若工具链不是标准SDK目录，设置ANDROID_JAR为android.jar、ANDROID_BUILD_TOOLS为对应工具目录。输出在build/company、build/family、build/family-guard，默认不加签名参数时生成**不可安装的未签名APK**。

`--debug-key`只生成本机开发密钥到.local并构建可调试包，不能放进公开Release。`--sign`使用仓库外发布密钥及环境变量TVHK_KEYSTORE、TVHK_KEY_ALIAS、TVHK_STORE_PASSWORD、TVHK_KEY_PASSWORD。家庭两包必须同一密钥。脚本不会打印密码；不要把环境变量值贴进Issue或CI日志。

## 品牌配置

复制config/company.json或family.json到.local，调整title；企业casting_package/meeting_package也可在电视菜单选择后保存。

```sh
python scripts/build.py --edition company --config .local/company.json --logo /你自己的/logo.png --debug-key
```

Logo仅打入本地APK，不进入Git；请用自己有权使用的PNG/JPEG并先缩放到电视适用尺寸。家庭照片适用同一路径。普通电视安装后也可通过系统文件选择器换图；本机无文件选择器时使用构建方式。

公开示例仅有中性矢量房子，没有示例儿童照片或AI成长形象。原型的成长动效经验保留在复盘中，公开版不拿真实孩子作分发素材。

## 已知范围

编译、策略测试、模拟ADB工作流和签名校验不证明电视上的HOME、自动启动、播放中到期或HDMI行为。请按acceptance.md另行验收。企业版和家庭版共用少量Java源，但各自manifest只注册所需入口；企业版不请求WRITE_SECURE_SETTINGS或无障碍权限。


## 企业网页任务包

用相同发布签名构建企业 APK 后运行 `python scripts/company_web.py build/company/tv-home-kit-company.apk /path/to/apksigner`，同时配置 JAVA_HOME。生成器核对签名证书，再更新 docs/company-bundle.js 和通用离线 ZIP。网页按用户当次选择在浏览器生成私人任务包。公开资产只含中性 APK 和工具。
