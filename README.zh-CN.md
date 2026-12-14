# KeyCrate · DBeaver 连接凭据管理器

[![CI](https://github.com/suheng1921/keycrate/actions/workflows/build.yml/badge.svg)](https://github.com/suheng1921/keycrate/actions/workflows/build.yml)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)
[![DBeaver](https://img.shields.io/badge/DBeaver-26.3.x-382a2a.svg)](https://dbeaver.io)
[![Java](https://img.shields.io/badge/Java-25-orange.svg)](https://adoptium.net)

**简体中文** · [English](README.md)

KeyCrate 是 **DBeaver Community Edition** 的 Eclipse 插件，把每个已保存的数据库连接放进同一个窗口：
URL、驱动、用户名和密码。密码默认掩码，只有经过明确确认后才会显示明文。此外还提供导入导出、
批量改密码，以及叠加在 DBeaver 自身安全存储之上的可选主密码。

```
数据库(D)
└── 管理数据库连接                                          Ctrl+Alt+Shift+M

KeyCrate - 数据库连接
  连接名        驱动     URL                              用户名  密码
  demo-sqlite   SQLite   jdbc:sqlite:C:\demo\shop.db              (集成认证)
  demo-mysql    MySQL    jdbc:mysql://db.example.com:3306/  demo   ●●●●●●●●●

  [显示密码] [复制密码] [刷新] [导出…] [导入…]
  [批量改密码…]                        [主密码…]            [关闭]

  状态行：共 2 个已保存的连接
```

> 本仓库**有意不提供截图**：真实截图会暴露本机路径、工作区标题和主机名。需要截图请用脱敏数据自行拍摄。

> **非官方项目。** 与 DBeaver Corp. 无任何隶属、背书或赞助关系。
> "DBeaver" 是 DBeaver Corp. 的商标，详见 [NOTICE](NOTICE)。

## 范围

KeyCrate 只做一件事：展示并管理 DBeaver **已经保存**的连接信息。
测试连接、执行 SQL、浏览库表、管理数据库用户这些能力留在 DBeaver 里。
完整的能力边界与非目标清单见 [docs/scope.md](docs/scope.md)。

## 功能

| 功能 | 说明 |
| --- | --- |
| 连接总览 | `数据库 → 管理数据库连接` 打开 *数据库连接* 窗口，列出每个已保存连接的 连接名 / 驱动 / URL / 用户名 / 密码。窗口为**非模态**：打开期间 DBeaver 主窗口仍可正常操作，再次执行该命令只会把已有窗口切到前台。 |
| 默认掩码 | 密码显示为 `●●●●●●●●`。点 *显示密码* 时每次打开窗口只需确认一次；若配置了主密码，则每次窗口首次涉及明文操作时验证一次主密码。 |
| 导出 | CSV、JSON、剪贴板（CSV / JSON 文本）、加密包 `.dbcm`。导出前先选择目标文件，导出后可一键在文件管理器中定位；明文密码需显式勾选，并明确标注风险。 |
| 导入 | 支持 CSV / JSON / `.dbcm`，带预览表和三种匹配策略（`URL + 用户名`、`连接名`、始终新建）。 |
| 批量改密码 | 一次为**已保存密码**的连接修改登录用户密码。只写入本地 DBeaver 配置，**不会连接数据库服务器**；集成认证等未保存密码的连接不受影响。密码强度只作建议，不影响提交。 |
| 主密码 | 「显示密码 / 复制密码 / 导出明文 / 导入 / 批量改密码」前的可选闸门。PBKDF2-HMAC-SHA256（20 万次迭代）保存校验值；验证一次后，在本次窗口关闭前不再重复验证。 |

## 安装

### 1. 本地更新站点（文件夹）

```powershell
.\tools\build.ps1        -JdkBin "C:\Java\jdk-25\bin"
.\tools\publish-site.ps1 -JdkBin "C:\Java\jdk-25\bin" -Zip
```

第一条命令构建 `dist\*.jar`；第二条发布 `releng\p2repo\`，并因 `-Zip` 额外打包出
`dist\KeyCrate-<version>-p2repo.zip`。

然后在 DBeaver 中：`帮助 → Install New Software… → Add… → Local…` → 选择 `releng\p2repo` →
勾选 **KeyCrate** → `Next` → 接受未签名内容提示 → 重启 DBeaver。

### 2. 本地归档（单个 zip）

从 Release 页面下载 `KeyCrate-<版本>-p2repo.zip`（或用 `tools\publish-site.ps1 -Zip` 自行生成），
然后 `帮助 → Install New Software… → Add… → Archive…` 选中该 zip 即可，无需解压。

> 向导只会在归档**根目录**查找 `content.jar` / `artifacts.jar`。如果拿到的 zip 把仓库放在子目录里，
> 它不能用于 *Archive…*——请先解压，再用 *Local…*。

### 3. 在线更新站点

`https://suheng1921.github.io/keycrate/p2/` —— 由发布工作流在每次 `v*` 标签时更新。
在 DBeaver 中：`帮助 → Install New Software… → Add…`，名称填 `KeyCrate`，地址填上面的 URL，
勾选 **KeyCrate** → `Next` → 接受未签名内容提示 → 重启 DBeaver。

发布机制见 [docs/online-install-plan.md](docs/online-install-plan.md)。

参数、选项与排障详见 [docs/install.md](docs/install.md)。

### 卸载

`帮助 → About → Installation Details → Installed Software` → 选中 **KeyCrate** → `Uninstall…` →
重启 DBeaver。

## 兼容性

| 组件 | 支持范围 |
| --- | --- |
| DBeaver | 26.3.x（Community 或 Enterprise，已验证 Windows x64） |
| Java 运行时 | DBeaver 内置的 JRE 25（26.3 自带 Temurin 25） |
| Eclipse 平台 | DBeaver 26.3 内置的那一版 |

KeyCrate 调用了 DBeaver 的内部 API（`DBPConnectionConfiguration`、
`AuthModelDatabaseNativeCredentials`）。它们不是公开 API，因此 bundle 在 manifest 里锁定了平台
版本范围，DBeaver 升级小版本线时需要重新构建。

## 密码是怎么读到的

DBeaver 把连接密码保存在自己的安全存储里（Windows 上走 `org.eclipse.equinox.security.win32` 的
DPAPI）。KeyCrate 运行在 DBeaver 进程内，直接向 DBeaver 索取明文，**从不自己解析或解密存储文件**：

1. `DBPConnectionConfiguration.getUserPassword()`
2. `getAuthModel().loadCredentials(container, config)` → `AuthModelDatabaseNativeCredentials`
3. 通过 `org.jkiss.dbeaver.model.secret` 做只读枚举
4. 仍然取不到时，该行标记为 `（未保存）`

完整调用链与限制见 [docs/credential-access.md](docs/credential-access.md)。

## 安全模型

* 除非你主动导出或设置主密码，否则不向磁盘写入任何内容。
* 配置主密码后，显示/复制密码、导出明文、导入、批量改密码都会在本次窗口首次操作时验证一次；验证失败直接拒绝操作。
* 明文导出仍需显式勾选并二次确认；`.dbcm` 的导出与导入始终需要它自己的口令。
* 主密码**只保护 KeyCrate 自身的敏感操作**。它不是 DBeaver 的密钥环，修改它不会重新加密 DBeaver 自身的存储。
* 漏洞报告方式见 [SECURITY.md](SECURITY.md)。

## 构建

需要 Maven 3.9+、JDK 25，并且首次 Tycho 构建需要联网。

```powershell
# 完整构建：bundle + feature + p2 仓库
mvn -B verify

# 仅 JDK 的单元测试（不需要 DBeaver）
mvn -B -pl tests/io.github.suheng1921.keycrate.tests test
```

不想用 Maven 时，脚本路径完全离线，只需要 JDK 和一份 DBeaver 安装：

```powershell
.\tools\build.ps1        -JdkBin "C:\Java\jdk-25\bin"
.\tools\test.ps1         -JdkBin "C:\Java\jdk-25\bin"
.\tools\publish-site.ps1 -JdkBin "C:\Java\jdk-25\bin" -Zip

# 不需要 DBeaver 安装的冒烟测试
.\tools\test.ps1 -JdkBin "C:\Java\jdk-25\bin" -JdkOnly
```

DBeaver 安装目录会自动探测（注册表、`%DBEAVER_HOME%`、常见路径），需要覆盖时传
`-DBeaverHome <目录>`。

更多内容见 [docs/development.md](docs/development.md)。

## 文档

技术文档目前为英文；如需中文版本请提 issue。

| 文档 | 内容 |
| --- | --- |
| [docs/scope.md](docs/scope.md) | KeyCrate 做什么，以及刻意留给 DBeaver 的部分 |
| [docs/install.md](docs/install.md) | 三条安装路径的细节、卸载、排障 |
| [docs/credential-access.md](docs/credential-access.md) | 在 DBeaver 进程内读取凭据的方式 |
| [docs/export-format.md](docs/export-format.md) | CSV / JSON / `.dbcm` 格式、编码规则、匹配策略 |
| [docs/master-password.md](docs/master-password.md) | 主密码文件、KDF 参数、闸门点、找回方式 |
| [docs/architecture.md](docs/architecture.md) | Bundle 结构、扩展点、包布局 |
| [docs/development.md](docs/development.md) | 构建、调试、目标平台、发布流程 |
| [docs/versioning.md](docs/versioning.md) | 日历版本号、唯一来源 `version.txt`、发布清单 |
| [docs/online-install-plan.md](docs/online-install-plan.md) | GitHub Pages 更新站点：现状与剩余步骤 |

发布采用日历版本号（`YYYY.MM.PATCH`，当前 `2026.12.0`），所有 MANIFEST、feature、category
与 pom 的版本都取自 `version.txt`。

## 参与贡献

欢迎提交 issue 与 pull request，详见 [CONTRIBUTING.md](CONTRIBUTING.md)。
提交必须带有 DCO 的 `Signed-off-by` 行。

## 许可证

Apache License 2.0，见 [LICENSE](LICENSE)。
