# workflow 需要改什么（原生版构建衔接）

原生代码已推到仓库 `mrwmxi/tingxue-app` 的 **`native-ios` 分支**（新目录 `native-ios/`
+ `scripts/ios-native-build.sh`），没有动 `main`，也没有覆盖 Capacitor 构建所需文件
（`scripts/ios-build.sh`、`src/`、`package.json` 等原样保留）。
Muse GitHub 连接器推不了 `.github/workflows/`，所以 workflow 改动需要人在浏览器里做，
改动只有一处核心行：

## 必改（1 行）

`.github/workflows/ios.yml` 里 Build 步骤：

```diff
       - name: Build unsigned IPA
         id: build
         run: |
           set -o pipefail
-          bash scripts/ios-build.sh 2>&1 | tee /tmp/build.log
+          bash scripts/ios-native-build.sh 2>&1 | tee /tmp/build.log
```

## 可选（省时间，不改也能跑）

删掉 `actions/setup-node` 步骤（原生构建不用 Node）；保留也只是多装几十秒。

## 不用改的部分（已对齐）

- 触发：push `main` / `workflow_dispatch` 不变。
- artifact：原生脚本产物同为 `release/tingxue.ipa` + `release/tingxue.ipa.sha256`。
- `ipa-output` 分支回写（base64 分片 / 失败日志 / status.json）原样复用。

## 推荐操作顺序（避免白跑一次 Capacitor 构建）

1. GitHub 网页切到 `native-ios` 分支，编辑 `.github/workflows/ios.yml` 改上面那一行，提交到该分支。
2. 把 `native-ios` 合并进 `main`（Pull Request 或 Compare & merge）。
3. 合并的 push 触发 workflow → macOS runner 跑 `scripts/ios-native-build.sh` →
   未签名原生 IPA 回写 `ipa-output` 分支，取回拼装校验后巨魔安装。

若先合并再改 workflow，合并那次 push 会先白跑一次旧 Capacitor 构建（浪费 macOS 分钟，
并把 `ipa-output` 覆盖成旧包），之后改 workflow 的 push 才会构建原生版。两种都能成，
推荐上面的顺序。

## 原生构建脚本做的事

`scripts/ios-native-build.sh`：探测 `native-ios/` 工程 → 纯 Python 生成 1024 图标 PNG →
`xcodebuild -project native-ios/Tingxue.xcodeproj -scheme Tingxue -configuration Release
-sdk iphoneos CODE_SIGNING_ALLOWED=NO` 未签名构建 → 校验 Info.plist（应用名/bundle id/
后台音频）→ 打包 `Payload/Tingxue.app` 为 `release/tingxue.ipa` + sha256。
