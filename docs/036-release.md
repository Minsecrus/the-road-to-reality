# 发版与 wiki 部署

三个工作流都在 `.github/workflows/`：

| 文件 | 什么时候跑 | 做什么 |
|---|---|---|
| `check.yml` | 合并请求；手动；被下面两个调用 | 编译、单元测试、游戏测试、反应配平、资源检查、构建 wiki |
| `pages.yml` | 推送到 `main`；手动 | 检查通过后把 wiki 发布到 GitHub Pages |
| `release.yml` | 推送 `v*` 标签 | 核对版本号，检查通过后建 GitHub Release，附模组 jar 和 `SHA256SUMS.txt` |

世界生成检查、隐藏客户端检查和展示存档不在 CI 里，发版前在本机跑（docs/031、032、035）。

## 第一次使用

1. 仓库 Settings → Pages → Source 选 **GitHub Actions**。
2. 三个工作流文件要在 `main` 上，`pages.yml` 才会触发。
3. 站点地址是 `https://minsecrus.github.io/the-road-to-reality/`。换自定义域名时，在 Settings → Secrets and variables → Actions → Variables 里加 `WIKI_BASE`，值为 `/`。

## 发一个版本

1. 改 `gradle.properties` 的 `mod_version`。版本号只写在这一处，`neoforge.mods.toml` 构建时自动填。
2. 提交并推送到 `main`，等 Pages 工作流变绿。
3. 打标签并推送，标签必须是 `v` 加版本号，不一致会直接失败：

   ```
   git tag v0.1.2
   git push origin v0.1.2
   ```

带连字符的版本（`0.2.0-beta.1`）发成预发布。更新说明由 GitHub 按上一个标签以来的合并请求生成，发布后可以在网页上改。

检查失败时不会建 Release。修好后删掉标签重打：`git push origin :v0.1.2`，`git tag -d v0.1.2`，再从第 3 步开始。
