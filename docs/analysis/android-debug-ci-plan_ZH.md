# Android Debug CI 计划（2026-12-15）

## 当前状态与基线
- 分支：`very-not-stable-dev`
- 基线提交：`04aed8b9644a87d61a614a412623046f3cb7d781`
- `.github/workflows/build-debug.yml` 已能构建 arm64 native 二进制和 Debug APK，但目前只能手动触发。
- Release workflow 面向 `main`，不是此开发分支的 Debug 构建流程。

## 目标与约束
- 推送代码到 `very-not-stable-dev` 时自动运行现有 Debug 构建。
- 保留手动 `workflow_dispatch`。
- 将 Debug APK 发布为 `ghostlock-debug` artifact。
- 不更改编译器版本、ONDK 版本、Rust 工具链、构建任务、签名或应用行为。
- 本批次不实现开机自动打开 UI。Android 限制后台启动 Activity；除非确认存在受支持的特权启动路径，否则应使用需要用户操作的通知。不得自动运行 exploit。

## 修改清单
- `.github/workflows/build-debug.yml` → 为 `very-not-stable-dev` 添加 push 触发器，并忽略仅 Markdown 的变更 → 在开发分支提交时运行 CI，不重复创建 workflow。
- 本计划 → 在修改 workflow 前记录范围与验证方式。

## 数据流与控制流差异
- 修改前：开发者必须手动触发 Debug workflow。
- 修改后：向 `very-not-stable-dev` 推送代码会运行同一构建；仅 Markdown 的推送不会触发。
- 构建步骤不变：配置 ONDK/NDK → 构建 arm64 native 二进制 → Gradle Debug APK → 上传 artifact。
- 不改变运行时、启动流程或 exploit 执行。

## 兼容性与回滚
- 保留原有手动触发方式。
- 回退 workflow 触发器即可恢复为仅手动运行。

## 验证矩阵
| 检查 | 预期结果 |
|---|---|
| 向 `very-not-stable-dev` 推送非 Markdown 提交 | GitHub Actions 启动 `build-debug` |
| `Build Ghostlock binary` | 退出码为 0 |
| `Build Debug APK` | 退出码为 0，生成 arm64 APK |
| `upload-artifact` | 发布 `ghostlock-debug` |
| 仅 Markdown 的推送 | 不启动此 workflow |

## 明确保留
- 不修改 `main` 和 Release workflow。
- 不修改 Native exploit 代码、profiles、Kotlin UI、Manifest 或启动行为。
- 只有用户明确点击 `onRun()` 才能执行 exploit。

## 进度
- [x] 检查现有 workflow 与构建配置
- [x] 设计并记录 CI 触发器变更
- [ ] 提交 workflow 触发器
- [ ] 验证 GitHub Actions 运行与 APK artifact
