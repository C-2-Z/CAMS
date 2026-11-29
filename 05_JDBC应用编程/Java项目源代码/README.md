# CAMS JDBC 命令行应用

本项目实现课程大作业的任务五，使用已有 CAMS 五张表完成基础资料管理、选退课、成绩维护和统计查询。数据库地址、端口、库名、账号和密码均由运行环境提供，Java 源码和打包后的 JAR 不保存连接凭据。

## 环境

| 项目 | 版本或要求 |
| --- | --- |
| JDK | 17 或以上，推荐 17/21 |
| 构建工具 | Maven 3.9 或以上 |
| 数据库 | MySQL 8.x，项目设计目标为 MySQL 8.4 LTS；使用 InnoDB |
| JDBC 驱动 | MySQL Connector/J 9.7.0，Maven 自动下载 |
| 程序形式 | Java 命令行应用，无 Spring 依赖 |

首次构建需要联网下载 Maven 依赖。连接服务器时，需要运行电脑能访问数据库端口，数据库账号也需要具有相应主机授权。驱动版本已固定在 `pom.xml`，兼容信息可查阅 [Connector/J 官方发布记录](https://dev.mysql.com/doc/relnotes/connector-j/en/news-9-7-0.html)。

## Windows 本机配置与启动

已配置好的本机可以直接双击本目录的 `run.cmd`；它会自动切换到项目目录后启动程序。如果尚未构建 JAR，会先调用 Maven 构建。命令行也可以运行 `run.cmd --check` 检查连接。

在另一台已安装 JDK、Maven 和 MySQL 的 Windows 电脑上，可在 PowerShell 7 中执行：

```powershell
mvn package
.\scripts\setup-local.ps1
```

脚本在本机安全提示中读取 MySQL 管理员密码，不把密码放到命令行参数或源代码中，也不修改管理员密码。默认连接 `127.0.0.1:3306` 并使用 `cams`，可以通过 `-DatabaseHost`、`-DatabasePort`、`-DatabaseName`、`-AdminUser` 参数调整；若未找到 MySQL 客户端，使用 `-MySqlClient` 指定 `mysql.exe` 路径。

脚本只在空库中建表，已有完整的五张表会保留；仅五张表全部为空时导入演示数据。检测到部分表或无关表时停止，避免覆盖。运行账号使用随机名称和随机密码，只授予目标库的 SELECT、INSERT、UPDATE、DELETE 权限，并限定从数据库服务器的本机登录。这是本机配置脚本；远程服务器的账号与主机授权应由服务器管理员提供。

生成的 `config/db.properties` 仅当前 Windows 用户可读，已被 Git 忽略。临时管理员凭据在脚本结束时清空；脚本还生成不含密码的本机状态文件 `config/local-setup-status.json`，同样不提交。已有可用本地配置时直接复用；已有配置无法连接时停止，避免覆盖。

## 1 初始化自己的数据库

数据库脚本位于仓库根目录的 `04_数据库实现/`，按下面的顺序在 MySQL Workbench、IDEA 数据库工具或 MySQL 客户端中执行：

1. `create_tables.sql`：创建数据库和五张表。
2. `insert_data.sql`：可选，导入课程提供的虚构演示数据。
3. `query.sql`：可选，核对查询结果。

现有脚本默认创建并选择 `cams`。如果你的数据库由服务器管理员预先创建，或你想使用其他库名，请在**待执行的脚本副本**中移除 `CREATE DATABASE`，把各脚本的 `USE cams` 改为你的库名，再执行。仅在客户端选择数据库不会覆盖脚本中的 `USE`。库名应与后面的 JDBC URL 保持一致，不需要修改任何 Java 代码。

建表和样本插入脚本按一次性初始化设计，请在新建的空库中执行，避免重复建表或重复插入。日常运行账号只需目标库的 `SELECT`、`INSERT`、`UPDATE`、`DELETE` 权限；建库、建表可使用独立的初始化账号。应用正常启动和 `--check` 均不创建、清空或自动重建数据库。

## 2 配置连接

在本 README 所在目录运行以下命令。程序支持两种配置方式，可以混用。

### 方式 A 本地配置文件

PowerShell：

```powershell
Copy-Item config/db.properties.example config/db.properties
```

macOS / Linux：

```bash
cp config/db.properties.example config/db.properties
```

编辑生成的 `config/db.properties`，填写自己的连接信息：

```properties
db.url=jdbc:mysql://localhost:3306/cams?sslMode=PREFERRED&connectionTimeZone=LOCAL
db.user=YOUR_DATABASE_USER
db.password=YOUR_DATABASE_PASSWORD
db.connectTimeout=5000
db.socketTimeout=15000
```

这只是示例，程序没有默认主机、库名、账号或密码。可以把 `localhost`、`3306` 和 `cams` 替换成自己的地址、端口和库名。文件使用 UTF-8，密码不加引号；Java properties 中的反斜杠需要写成 `\\`，包含特殊字符的密码也可以直接通过环境变量提供。明确配置 `db.password=` 表示使用空密码，省略该项则视为配置缺失。

默认读取**当前工作目录**中的 `config/db.properties`。运行于其他目录时，推荐显式指定绝对路径：

```powershell
java -jar target/cams-jdbc.jar --config "D:/private/cams-db.properties" --check
```

`config/db.properties` 已加入仓库 `.gitignore`；提交的只有示例文件。自定义配置文件建议存放在仓库以外。

### 方式 B 环境变量

PowerShell：

```powershell
$env:CAMS_DB_URL = 'jdbc:mysql://your-db-host:3306/your_database?sslMode=PREFERRED&connectionTimeZone=LOCAL'
$env:CAMS_DB_USER = 'YOUR_DATABASE_USER'
$env:CAMS_DB_PASSWORD = 'YOUR_DATABASE_PASSWORD'
```

macOS / Linux：

```bash
export CAMS_DB_URL='jdbc:mysql://your-db-host:3306/your_database?sslMode=PREFERRED&connectionTimeZone=LOCAL'
export CAMS_DB_USER='YOUR_DATABASE_USER'
export CAMS_DB_PASSWORD='YOUR_DATABASE_PASSWORD'
```

在 IDEA 中运行 `edu.cams.Main` 时，也可以在 Run Configuration 的 Environment variables 中配置。程序不会自动加载 `.env` 文件。

| 环境变量 | 对应配置项 | 说明 |
| --- | --- | --- |
| `CAMS_DB_URL` | `db.url` | 完整 JDBC URL，包含实际主机、端口、库名及驱动参数 |
| `CAMS_DB_USER` | `db.user` | 数据库账号 |
| `CAMS_DB_PASSWORD` | `db.password` | 数据库密码，单独提供，不放进 URL |
| `CAMS_DB_CONNECT_TIMEOUT` | `db.connectTimeout` | 建连超时，毫秒，默认 5000，必须为正整数 |
| `CAMS_DB_SOCKET_TIMEOUT` | `db.socketTimeout` | 读取超时，毫秒，默认 15000，必须为正整数 |
| `CAMS_CONFIG` | 无 | 配置文件路径，支持绝对路径 |

**优先级：每个连接字段均为环境变量高于配置文件。** 配置文件路径为 `--config` 高于 `CAMS_CONFIG`，最后使用默认路径。显式指定但不存在的配置文件会报错。若使用环境变量后修改配置文件不生效，应先检查当前终端/IDE 中是否仍设置了覆盖变量。

### 服务器数据库与 TLS

服务器连接仍使用同一套配置，把主机、端口和库名改为服务器提供的信息。驱动参数放在 JDBC URL 中，使用 `&` 连接。服务器已配置可信证书时，可以使用：

```properties
db.url=jdbc:mysql://db.example.com:3306/team_database?sslMode=VERIFY_IDENTITY&connectionTimeZone=LOCAL
```

需要私有 CA 的服务器还应按管理员提供的方式配置 JVM 信任库或 Connector/J 证书参数。示例中的 `sslMode=PREFERRED` 优先尝试 TLS，但不验证服务器身份；需要身份验证的远程连接使用 `VERIFY_IDENTITY`，并使主机名与证书匹配。

如果遇到 `Public Key Retrieval is not allowed`，应先核对服务器 TLS 配置或按管理员要求提供服务器 RSA 公钥。程序不会自动开启 `allowPublicKeyRetrieval` 或关闭 TLS。TLS 参数说明见 [Connector/J 官方文档](https://dev.mysql.com/doc/connector-j/en/connector-j-connp-props-security.html)。

## 3 构建与运行

在 `05_JDBC应用编程/Java项目源代码/` 中执行：

```bash
mvn clean verify
java -jar target/cams-jdbc.jar --check
java -jar target/cams-jdbc.jar
```

`target/cams-jdbc.jar` 已包含 JDBC 驱动及其运行依赖，不必再手动设置 classpath 或复制驱动 JAR。配置文件放在 JAR 外，复制 JAR 到另一台有 JDK 17+ 的电脑后，仍可使用该电脑自己的环境变量或 `--config` 路径连接数据库。

可用参数：

```text
--help / -h       显示帮助，不读取连接配置
--config 路径    指定外部数据库配置文件
--check          仅检查连接与五张表的字段，不进入菜单，不写入数据
```

退出码：`0` 为正常退出或检查通过，`1` 为数据库错误，`2` 为配置、参数或输入流错误。程序给出中文错误提示，不输出密码、完整连接 URL 或原始数据库异常堆栈。

终端应使用支持中文的字体。若 Windows 终端出现乱码，可先运行 `chcp 65001`；IDE 控制台设为 UTF-8。交互终端使用其字符集，重定向输入输出使用 UTF-8。

## 4 功能与分层

| 入口 | 功能 |
| --- | --- |
| 教务管理员 / 学生管理 | 添加、按学号/入学年查询、修改、删除学生 |
| 教务管理员 / 教师管理 | 教师完整增删改查 |
| 教务管理员 / 课程管理 | 课程完整增删改查，校验学分 |
| 教务管理员 / 教学班管理 | 开班、按学期查询、修改教师/课程/容量、删除空班 |
| 教务管理员 / 学期统计 | 容量、已选人数、剩余名额、已评分人数、平均分、及格率 |
| 学生 | 查看教学班、本人选课和成绩、选课、退课 |
| 教师 | 本人教学班、班级名单、录入与修改本班成绩 |

课程演示通过选择角色和输入已有学号/工号确定当前身份，**没有口令登录**。选定学生身份后不能在其菜单中切换要操作的学号；教师查询和写入均限定本人教学班。这实现课程业务范围校验，不能替代真实部署中的用户认证。

```text
src/main/java/edu/cams/
├── Main.java                    参数解析、启动检查
├── config/DatabaseConfig.java   外部配置读取与校验
├── util/                       JDBC、输入校验、异常提示及事务管理
├── dao/                        五张表的数据访问与多表查询
├── service/EnrollmentService.java 选退课、录分、教学班修改的事务业务
└── ui/ConsoleApp.java           命令行菜单与结果展示
```

DAO 使用 `PreparedStatement` 绑定用户参数，`ResultSet`、语句和连接通过 try-with-resources 关闭。多表查询使用 JOIN，统计保留空班；`NULL` 成绩不计入平均分及及格率的分母，零分正常计入。

选课、退课、录分、教学班修改和删除均经服务层执行：保存连接设置，切换 `READ COMMITTED`、关闭自动提交，先 `SELECT ... FOR UPDATE` 锁定目标教学班，再校验并写入，成功提交，拒绝或失败回滚，最后恢复连接设置并关闭。回滚失败时直接关闭连接，避免开启自动提交意外提交残留数据。并发协议依据 [MySQL 锁定读文档](https://dev.mysql.com/doc/refman/8.4/en/innodb-locking-reads.html)。

容量不能低于现有选课人数；同一教学班不能重复选课；已评分记录不可退课；只有任课教师可以录分；成绩为 0–100、最多两位小数。编号遵循数据库主外键约束，存在下游引用时拒绝删除。当前项目允许同一学生选同一课程的不同教学班，与现有需求约定保持一致。

## 5 测试

```bash
mvn test
```

不提供测试数据库时，运行配置优先级和事务控制单元测试，14 个 MySQL 集成测试会显示为跳过。连接生产数据库不是单元测试的前提。

执行真实 MySQL 集成测试时，使用**专用测试服务器或专用测试账号**，设置：

```powershell
$env:CAMS_TEST_DB_URL = 'jdbc:mysql://localhost:3306/?sslMode=PREFERRED'
$env:CAMS_TEST_DB_USER = 'YOUR_TEST_DATABASE_USER'
$env:CAMS_TEST_DB_PASSWORD = 'YOUR_TEST_DATABASE_PASSWORD'
mvn verify
```

Bash 下使用同名变量并通过 `export` 设置。测试账号需要创建和删除数据库的权限。测试自动建立随机命名的 `cams_test_<UUID>` 数据库，读取第四部分的原始 SQL 建表和导入样本；每个测试重置该随机库，结束后仅删除该随机库。测试不清空 URL 中原有数据库，也不使用 `CAMS_DB_*` 业务连接配置。如果进程被强制中止，随机测试库可能留在测试服务器上。

集成测试覆盖 CRUD、约束拒绝、参数绑定、选退课、权限与成绩、统计空值、写入后的实际回滚、并发争抢最后一个名额，以及命令行错误后继续操作。详见 `功能测试记录.md`。测试结果输出在 `target/surefire-reports/`。

## 6 运行演示

导入第四部分样本后，可按以下顺序演示，产生的修改仅应在演示库中进行：

1. 进入教务菜单，查询 2026 级学生，再添加一个新学号，查询、修改并删除该学生。
2. 以 `S010` 进入学生菜单，选教学班 `2`，查询本人选课，然后退课。
3. 同一学生尝试选择教学班 `1`，样本中该班容量为 3 且已满，程序拒绝。
4. 以 `T001` 进入教师菜单，查看教学班 `1` 名单，为 `S003` 录入成绩 `0`。
5. 以 `S003` 尝试退掉教学班 `1`，程序因已有成绩拒绝。
6. 在教务菜单查看 `2026-1` 统计，核对空班、未录入成绩与零分。

实际功能运行截图应保存到上级目录 `程序运行截图/`，展示菜单输入、业务结果与异常提示；测试日志不能替代实际运行截图。
