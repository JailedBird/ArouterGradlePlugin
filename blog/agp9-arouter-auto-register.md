# AGP 9 ARouter 编译提速：用 POST_COMPILATION_CLASSES 替代 ALL toTransform

> GitHub 仓库：[JailedBird/ArouterGradlePlugin](https://github.com/JailedBird/ArouterGradlePlugin)
> 版本更新说明与 AGP / Gradle 兼容要求：[README · 更新说明](https://github.com/JailedBird/ArouterGradlePlugin#更新说明)

## 0. 快速说明和接入

### 核心收益：编译提速

**2.0.0 最重要的目标不是换 API，而是解决构建慢，尤其是增量构建慢。**

- **不再全量复制 class 和资源**：旧方案会把所有项目类、子模块 JAR、外部依赖 JAR 重新读取并打包成一个 JAR；新方案只读扫描路由包，最终只新增 3 个很小的聚合类。
- **不再破坏增量 Dexing 的输入边界**：不再用 `Scope.ALL` 替换整个 `CLASSES`，项目类、子模块 JAR、外部依赖 JAR 的原有边界得以保留，避免“改一个方法体就重新处理大 JAR”。
- **把工作量从 O(全部 class + 资源) 降到 O(路由类 + 1 个 LogisticsCenter)**：旧实现的主要耗时在 stream copy + merge，不在扫描。

仓库早期实测：**扫描路由类 11ms，全量 transform（stream copy + merge）1800+ms**；公开的 Booster 对照实验中，`ALL` 单 JAR 聚合把只改一个方法体的构建从 3.775s 拖到 91.030s，而逐类 Instrumentation 为 3.092s。具体耗时随工程规模变化，但结论一致：**避免 `ALL` 单 JAR 聚合，是编译提速的关键。**

### 它解决什么问题

一句话：**把 ARouter 自动注册从「ALL 作用域的 `toTransform` 全量读取 + 单 JAR 全量写出」改成了「只读扫描 + 极小产物追加 + 单类 Instrumentation」。**

这正是旧实现慢的根因：

- 旧实现会把 **app 自身的 class、所有子模块的 class、所有外部依赖 JAR 以及它们里面的资源** 全部读取一遍，再压缩写进一个输出 JAR；
- 这个任务随着依赖规模线性增长，而 ARouter 真正关心的只有 `com/alibaba/android/arouter/routes/` 下面的少量路由类，以及 `LogisticsCenter.class` 这一个类；
- 更严重的是，`Scope.ALL` 作用域改写 `ScopedArtifact.CLASSES` 会把原本独立的 project classes、subproject JAR、external library JAR 合并成一个整体，破坏 AGP 下游的增量 Dexing 边界。一个方法体变化，也可能导致大 JAR 重新进入昂贵的 DEX 流程。

2.0.0 之后：

- **不再使用 `Scope.ALL + toTransform(ScopedArtifact.CLASSES)`**；
- 只通过只读的 `ScopedArtifact.POST_COMPILATION_CLASSES` 扫描路由类；
- 只生成 3 个很小的聚合类，并通过 `Scope.PROJECT + toAppend(CLASSES)` 追加；
- 只用 AGP Instrumentation API 改写 `LogisticsCenter` 一个类，不复制、不合并任何其他 class 和资源。

所以，**如果你是因为 AGP 8/9 下 ARouter 自动注册插件接入 `toTransform` 后构建很慢、增量构建退化、`dexBuilder`/`mergeDex` 被拖慢而看到这篇文章，这个项目就是来解决这个问题的。**

### 版本要求

| 组件 | 最低版本 | 说明 |
| --- | --- | --- |
| 本插件 | 2.0.0 | 新架构从 2.0.0 开始 |
| AGP | **9.0.0** | 依赖 `ScopedArtifact.POST_COMPILATION_CLASSES` |
| Gradle | **9.1.0** | AGP 9.0 的最低要求 |

> 仍在 AGP 7.4–8.x 的项目请继续使用插件 1.0.3。1.x 走的是旧的 `ALL + toTransform` 方案，能工作，但仍存在本文讨论的性能问题。

### 接入方式

在 **app 模块**应用插件，ARouter 原有的依赖与路由类生成配置保持不变：

```kotlin
plugins {
    id("com.android.application")
    id("io.github.JailedBird.ARouterPlugin") version "2.0.0"
}

dependencies {
    implementation("com.alibaba:arouter-api:1.5.2")
}
```

注意：

- Android Library 子模块**不要应用本插件**。子模块只需要按原有方式生成自己的路由类，由 app 模块依赖即可；插件会在 app 的 `Scope.ALL` 中扫描到子模块和外部 JAR 中的路由类。
- 开启 `minifyEnabled = true` 时，必须保留 ARouter 反射实例化所需的无参构造器，具体配置见 [README · 混淆配置](https://github.com/JailedBird/ArouterGradlePlugin#混淆配置)。

## 1. 背景：AGP 7、8、9 的升级和 `toTransform` 为什么拉跨

### 1.1 AGP 7：从 `registerTransform` 到 Variant/Artifacts API

ARouter 官方早期的 `arouter-register` 插件基于 AGP 的 `Transform API`：

- 通过 `android.registerTransform` 注册一个全局 Transform；
- Transform 会在所有 class 编译完成后，对所有输入 JAR 和目录做一次全量扫描；
- 扫描到实现 `IRouteRoot`、`IInterceptorGroup`、`IProviderGroup` 的类之后，再改写 `LogisticsCenter.loadRouterMap()`，插入 `register("...")` 调用。

这套 API 的问题是：

1. Transform 之间是串行的，而且每个 Transform 都要把输入 class **复制到输出**；
2. 工程中插件越多，class 被复制、扫描的轮次越多；
3. 增量能力和构建缓存很难做好。

AGP 7.2 开始废弃 `Transform API`，AGP 7.4 提供了新的 `ScopedArtifacts` 能力，例如：

```kotlin
variant.artifacts
    .forScope(ScopedArtifacts.Scope.ALL)
    .use(taskProvider)
    .toTransform(
        ScopedArtifact.CLASSES,
        MyTask::allJars,
        MyTask::allDirectories,
        MyTask::output
    )
```

`toTransform` 拿到的是完整 class 集合（`allJars` + `allDirectories`），任务负责输出**替换后的完整 class 集合**。

### 1.2 AGP 8：旧 API 被删除，社区只能迁到 `toTransform(ALL)`

AGP 8.0 直接移除了 `com.android.build.api.transform.*`，`registerTransform` 编译失败。官方态度是：

- 没有一个统一的新 API 可以 1:1 替代 `Transform API`；
- 不同的需求应该使用不同的新 API；
- 对全程序分析/全量 class 变换，官方提供了 `ScopedArtifacts + toTransform(CLASSES)`；
- 官方也明确提示：全量变换的构建成本较高，建议按构建类型显式开启。

于是 AGP 8 时期很多路由插件、字节码插件都迁移成了：

```kotlin
variant.artifacts
    .forScope(ScopedArtifacts.Scope.ALL)
    .use(taskProvider)
    .toTransform(ScopedArtifact.CLASSES, ...)
```

**功能上能跑，但性能问题没有消失，只是从旧 `Transform` 换了一个名字。**

这里需要澄清一个容易混淆的点：**`toTransform` 并不是废弃 API**，它仍然是 AGP 推荐的整组 class 变换入口之一。问题不在 API 是否合法，而在于使用方式：

> ARouter 只需要“全量**读**路由类 + 修改一个已有类 + 其余原样透传”，但 `toTransform(ALL)` 要求我们“全量**读** + 全量**写**”。

这就像为了改一页纸，把整本书重新抄一遍。

### 1.3 AGP 9：`POST_COMPILATION_CLASSES` 提供了只读快照

AGP 9.0.0 新增了 `ScopedArtifact.POST_COMPILATION_CLASSES`（目前标注 `@Incubating`）。它的语义是：

- 源码编译及依赖产生的 `.class` 文件；
- 按 `Scope` 决定只包含项目自身，还是包含依赖；
- **只读**，不能直接写入或替换；
- `CLASSES` 等于 `POST_COMPILATION_CLASSES` 加上编译后追加/变换进 `CLASSES` 的内容；
- 向 `CLASSES` 追加或变换，不会改变 `POST_COMPILATION_CLASSES` 这份只读快照。

官方建议的使用模式就是：

> 既要读取已编译的 class，又要生成新 class 时，读取 `POST_COMPILATION_CLASSES`，把生成结果追加到 `CLASSES`。

这也正是 Hilt 2.59 适配 AGP 9 时使用的 API。

### 1.4 `toTransform(ALL)` 为什么慢，以及为什么“失去增强编译”

把问题拆开看，主要是三层：

#### 第一层：任务自身在做大量无用 I/O

旧任务需要：

- 遍历所有 class 目录，把每个文件写入输出 JAR；
- 遍历所有依赖 JAR，把每个 entry 解压、再压缩写入输出 JAR；
- 只有路由包下的少量 class 会被 ASM 解析；
- 只有 `LogisticsCenter.class` 一个 class 会被改写。

仓库早期提交里有一组实测记录：

```text
scan ARouter class: 11 ms
transform (stream copy) + merge: 1800+ ms
```

也就是说，**扫描路由类本身并不慢，慢的是把全部 class 和资源复制到新 JAR 的过程。**

#### 第二层：单 JAR 聚合破坏了下游增量 Dexing 的边界

AGP 下游的 DEX 流程原本可以按 project classes、子模块 JAR、外部依赖 JAR 做较细粒度的增量处理。但是当 `Scope.ALL` 的 `CLASSES` 被一个用户任务替换后：

- AGP 会认为整个 `ALL` 范围的 class 都被改动；
- 内部会关闭部分优化后的构建路径，例如不再使用优化后的 dexing artifact transform；
- 原本独立的 project/subproject/external library 分组被合并；
- 下游任务看到的输入是一个“整体变了的聚合 JAR”。

只要里面有一个 class 变了，聚合 JAR 就变了；对于 JAR 输入，增量筛选往往只能看到“JAR 根路径变化”，于是大量 class 要重新进入 DEX 流程。

Booster 的公开 issue 给出了很直观的对照实验（80,859 个 class entry，只改一个 Kotlin 方法体）：

| 模式 | 中位构建耗时 |
| --- | ---: |
| 不启用聚合 | 3.775s |
| `ALL` 单 JAR 聚合，甚至 0 个 Transformer | 91.030s |
| 改成 AGP 逐类 Instrumentation | 3.092s |

这是 Booster 项目公开实验的数据，不是本仓库的压测结果，但机制完全一致：**失败的不是某个具体插件，而是“ALL 作用域 + 全量聚合成单 JAR”这个模式。**

#### 第三层：增量构建和 Build Cache 收益被吃掉

单 JAR 任务的输出是一个整体文件：

- 没有按类增量输出的能力；
- 任务通常难以从 `@Incremental` 中获益；
- 单 JAR 输出本身也缺少稳定的细分边界，后续任务容易整体失效；
- 在实际开发中，即使只改动一个方法体，也可能带来明显的 DEX 耗时增长。

所以本文开头说的“失去增强编译”，更准确地说，是：**全量单 JAR 聚合破坏了 AGP 原本的增量编译、并行处理和增量 Dexing 边界。**

## 2. AGP 8 期间的一些方案尝试

### 2.1 社区方案一：只用 Instrumentation API 收集 + 插桩

参考：[你的插件想适配Transform Action? 可能还早了点](https://juejin.cn/post/7190196880469393463)

这篇文章的思路是直接使用 AGP 的逐类 Instrumentation API：

- 第一个 `AsmClassVisitorFactory` 扫描路由类，把类名放进一个静态集合；
- 第二个 `AsmClassVisitorFactory` 在扫描到 `LogisticsCenter` 时，从静态集合取出所有路由类，插入 `register(...)` 调用。

看起来比全量 `toTransform` 优雅很多，但实际运行结果不稳定：**有时候插桩成功，有时候完全没有插入代码。**

文章最后定位到两个问题。

#### 2.1.1 Instrumentation 是按 JAR/按类处理的，不是全量扫描

AGP 的 Instrumentation 管线会按输入单元分别处理，例如：

```text
先处理 arouter-api.jar -> 再处理 a.jar -> 再处理 b.jar
```

而 `LogisticsCenter` 位于 `arouter-api.jar` 中：

- 当它被处理时，后续 JAR 中的路由类还没有被扫描；
- 静态集合里可能还是空的；
- 等后面扫描到路由类时，`arouter-api.jar` 已经处理完了，`LogisticsCenter` 不会自动再处理一次。

用文章里的话说，假设有 a/b/c 三个 JAR 和 f1/f2 两个 Transform：

- 老 Transform：`(a+b+c)` 一起做 f1，再一起做 f2；
- 新的逐类 Action：对 a 做 f1/f2，对 b 做 f1/f2，对 c 做 f1/f2。

**全局扫描和跨 JAR 顺序依赖，是 Instrumentation API 的天然短板。**

#### 2.1.2 静态可变状态不可靠

文章里还发现：

- 在 Gradle 配置阶段，静态集合就已经有值了；
- 多次构建、缓存、worker 隔离等场景下，静态变量可能不重置、不共享，或者顺序不可控；
- 最终表现为“有时成功、有时失败”。

结论是：**涉及全局信息收集时，不要把结果放在插件类的静态变量里，而应该放到独立的 Task 输出中，由 Gradle 管理输入输出和任务依赖。**

### 2.2 本人的 `toGet + toAppend` 为什么会失败

在 AGP 8 时期，我也尝试过另一条看起来更轻量的路线：

```kotlin
// 1. 读取全部 class 做扫描
variant.artifacts.forScope(Scope.ALL)
    .use(scanTask)
    .toGet(ScopedArtifact.CLASSES, ...)

// 2. 只把生成的新 class 追加回去
variant.artifacts.forScope(Scope.PROJECT)
    .use(generateTask)
    .toAppend(ScopedArtifact.CLASSES, ...)
```

当时想法很直接：

- 扫描阶段只读，不复制；
- 生成阶段只输出一个很小的 class；
- 用 `toAppend` 把结果追加到 `CLASSES`。

但这条路线在 AGP 8 下失败了，原因有两层。

#### 2.3.1 读取 `CLASSES` 和追加 `CLASSES` 会形成循环/顺序冲突

AGP 8 没有 `POST_COMPILATION_CLASSES`，能拿到的只有 `ScopedArtifact.CLASSES`。

- `toGet(CLASSES)` 让任务读取最终的 `CLASSES`；
- `toAppend(CLASSES)` 又让任务成为 `CLASSES` 的产出者之一。

这会变成一个读写的环：

```text
scanTask 需要读 CLASSES
    -> CLASSES 需要包含 appendTask 的输出
        -> appendTask 需要 scanTask 的结果
            -> scanTask 又需要读 CLASSES
```

AGP 无法同时保证：

1. 扫描任务能看到**所有追加之前的完整编译结果**；
2. 生成结果又参与最终的 `CLASSES`。

结果就是循环依赖、任务顺序不可控，或者生成类不参与后续处理。

这就是 `POST_COMPILATION_CLASSES` 存在的原因：它提供了“追加之前的只读快照”，把读和写拆成了两个不同 artifact。

#### 2.3.2 `toAppend` 只能追加新类，不能替换已有的 `LogisticsCenter`

即使忽略循环问题，还有一个更根本的障碍：

- ARouter 要改的是 `com.alibaba.android.arouter.core.LogisticsCenter`；
- 这个类在 `arouter-api` 这个外部依赖 JAR 里，不是项目源码；
- `toAppend` 只能**新增** class 目录/JAR，不能覆盖已有 class。

如果追加一个同名的 `LogisticsCenter`：

- 可能触发 D8 duplicate class；
- 或者被 classpath 顺序决定由谁生效，完全不可靠。

如果只追加一个“路由注册类”而不修改 `LogisticsCenter`：

- 没有任何运行时入口会去调用它；
- ARouter 初始化仍然会执行原来的 `loadRouterMap()`，要么走 Dex 扫描，要么找不到路由。

所以在旧 API 组合下，**`toGet(CLASSES) + toAppend(CLASSES)` 既解决不了读写冲突，也解决不了“如何替换一个已存在的依赖类”的问题。**

#### 2.3.3 历史提交也证明：瓶颈不在扫描

仓库早期提交记录里有这样一条信息：

```text
By test, We can find scan arouter class spend 11ms,
but transform (stream copy) and merge cost 1800+ms
```

之后历史提交 `a78f93a` 尝试把流程拆成两个任务：

- `toGet(CLASSES)` 做扫描；
- 另一个 `toTransform(CLASSES)` 做改写和输出。

结果仍然要付出全量输出的成本：扫描任务自己的 output 甚至没有参与后续流程，真正占时间的依然是 `toTransform` 的全量复制和合并。再之后 `83fbdf8` 去掉了单独的扫描任务，回到单个 `ALL + toTransform` 任务。

### 2.3 小结：旧 API 缺少的三块拼图

ARouter 自动注册需要同时满足三个条件：

1. **全局视图**：知道 app、子模块、外部 JAR 里全部路由类；
2. **修改已有类**：改写依赖 JAR 中的 `LogisticsCenter`；
3. **不破坏构建边界**：不要全量复制 class，不要破坏增量 Dexing。

AGP 8 时期：

- Instrumentation 只有逐类视图，没有全局视图；
- `toTransform(ALL)` 有全局视图，但要全量输出；
- `toGet(CLASSES)` + `toAppend(CLASSES)` 有全量视图和轻量写入，但读写冲突，且不能替换 `LogisticsCenter`。

直到 AGP 9 出现 `POST_COMPILATION_CLASSES`，才能把这三件事拆开做。

## 3. 新方案的原理和实现

### 3.1 整体流程

```text
编译期代码生成路由类源码
        |
        v
Kotlin/Java 编译（app + feature 子模块 + 依赖）
        |
        v
POST_COMPILATION_CLASSES（只读快照，Scope.ALL）
        |
        v
ScanARouterRoutesTask（只扫描 routes 包，不复制 class/资源）
        |
        v
生成 3 个聚合类：Root / Interceptors / Providers
        |
        v
Scope.PROJECT + toAppend(CLASSES) 追加进项目 class
        |
        v
Instrumentation（只匹配 LogisticsCenter）插入 3 个注册调用
        |
        v
D8/R8 打包
```

整个方案可以概括为：**全量只读 + 极小生成 + 单类改写。**

### 3.2 第一步：只读扫描 `POST_COMPILATION_CLASSES`

插件在 app 的 `onVariants` 中注册扫描任务：

```kotlin
val scanTask = project.tasks.register(
    "${variant.name}ScanARouterRoutesTask",
    ScanARouterRoutesTask::class.java
)

variant.artifacts
    .forScope(ScopedArtifacts.Scope.ALL)
    .use(scanTask)
    .toGet(
        ScopedArtifact.POST_COMPILATION_CLASSES,
        ScanARouterRoutesTask::allJars,
        ScanARouterRoutesTask::allDirectories
    )
```

对应源码见 [ARouterPlugin.kt](../arouter-gradle-plugin/src/main/java/cn/jailedbird/arouter_gradle_plugin/ARouterPlugin.kt)。

扫描任务只做轻量工作：

- 目录只遍历 `com/alibaba/android/arouter/routes/` 子目录；
- JAR 只遍历名称命中路由包前缀的 entry；
- 用 ASM 判断类是否实现 `IRouteRoot`、`IInterceptorGroup`、`IProviderGroup`；
- 用 `SortedSet` 去重并排序，保证产物确定性；
- **不读取非路由 class 的内容，不复制任何文件。**

任务代码见 [RouteScanner.kt](../arouter-gradle-plugin/src/main/java/cn/jailedbird/arouter_gradle_plugin/RouteScanner.kt) 和 [ScanARouterRoutesTask.kt](../arouter-gradle-plugin/src/main/java/cn/jailedbird/arouter_gradle_plugin/ScanARouterRoutesTask.kt)。

这里用的是 `Scope.ALL`，因为路由类可能在：

- app 自己的 class 目录；
- 子模块的 classes.jar；
- 外部 AAR 依赖 JAR。

### 3.3 第二步：生成 3 个极小聚合类并 `toAppend`

扫描结果会生成 3 个聚合类，放在 `cn.jailedbird.arouter.generated` 包下：

```java
// 示意
public final class ARouterAutoRegisterRoot implements IRouteRoot {
    @Override
    public void loadInto(Map<String, Class<? extends IRouteGroup>> routes) {
        new ARouter$$Root$$app().loadInto(routes);
        new ARouter$$Root$$feature().loadInto(routes);
    }
}
```

另外两个类分别实现 `IInterceptorGroup`、`IProviderGroup`，逻辑相同：在 `loadInto` 中直接实例化扫描到的路由类并调用其 `loadInto`。

然后通过 `toAppend` 追加到 `CLASSES`：

```kotlin
variant.artifacts
    .forScope(ScopedArtifacts.Scope.PROJECT)
    .use(scanTask)
    .toAppend(
        ScopedArtifact.CLASSES,
        ScanARouterRoutesTask::outputDir
    )
```

对应源码见 [RouteAggregatorGenerator.kt](../arouter-gradle-plugin/src/main/java/cn/jailedbird/arouter_gradle_plugin/RouteAggregatorGenerator.kt)。

为什么不会形成循环：

- 输入是只读的 `POST_COMPILATION_CLASSES`；
- 输出是追加到 `CLASSES` 的新 class；
- 追加的 class 不会出现在 `POST_COMPILATION_CLASSES` 里，所以扫描任务不会再次扫描到自己生成的聚合类；
- 整个输出只有 3 个 class 文件，不再复制全量 class。

### 3.4 第三步：只对 `LogisticsCenter` 做单类 Instrumentation

最后需要解决“怎么让聚合类被执行”。

ARouter 运行时会调用：

```java
com.alibaba.android.arouter.core.LogisticsCenter.loadRouterMap()
```

这个方法内部会先设置 `registerByPlugin = false`，然后调用注册方法。

插件通过 AGP Instrumentation API 只匹配这一个类：

```kotlin
override fun isInstrumentable(classData: ClassData): Boolean {
    return classData.className == "com.alibaba.android.arouter.core.LogisticsCenter"
}
```

在 `loadRouterMap()V` 返回前插入：

```text
new ARouterAutoRegisterRoot()
registerRouteRoot(IRouteRoot)

new ARouterAutoRegisterInterceptors()
registerInterceptor(IInterceptorGroup)

new ARouterAutoRegisterProviders()
registerProvider(IProviderGroup)
```

这三个 `registerXxx` 都是 `LogisticsCenter` 自己的 private static 方法，而字节码是直接插入同一个类的方法里，因此可以合法调用；它们内部会调用 `markRegisteredByPlugin()`，把 `registerByPlugin` 置为 `true`，这样 ARouter 初始化时就不会再走 Dex 扫描。

插件注册方式如下：

```kotlin
variant.instrumentation.transformClassesWith(
    ARouterLogisticsClassVisitorFactory::class.java,
    InstrumentationScope.ALL
) {
    // 无额外参数
}

variant.instrumentation.setAsmFramesComputationMode(
    FramesComputationMode.COMPUTE_FRAMES_FOR_INSTRUMENTED_METHODS
)
```

对应源码见 [ARouterLogisticsClassVisitorFactory.kt](../arouter-gradle-plugin/src/main/java/cn/jailedbird/arouter_gradle_plugin/ARouterLogisticsClassVisitorFactory.kt)。

这里虽然使用了 `InstrumentationScope.ALL`（因为 `LogisticsCenter` 来自外部依赖），但 factory 的 `isInstrumentable` 只命中一个类，**不是再对全部 class 做一次 transform**。

### 3.5 关键代码串起来

```kotlin
project.plugins.withId("com.android.application") {
    val androidComponents =
        project.extensions.getByType(ApplicationAndroidComponentsExtension::class.java)

    androidComponents.onVariants { variant ->
        val scan = project.tasks.register(
            "${variant.name}ScanARouterRoutesTask",
            ScanARouterRoutesTask::class.java
        )

        // 1. 只读扫描所有已编译 class
        variant.artifacts
            .forScope(ScopedArtifacts.Scope.ALL)
            .use(scan)
            .toGet(
                ScopedArtifact.POST_COMPILATION_CLASSES,
                ScanARouterRoutesTask::allJars,
                ScanARouterRoutesTask::allDirectories
            )

        // 2. 只追加三个生成的小聚合类
        variant.artifacts
            .forScope(ScopedArtifacts.Scope.PROJECT)
            .use(scan)
            .toAppend(
                ScopedArtifact.CLASSES,
                ScanARouterRoutesTask::outputDir
            )

        // 3. 只改写 LogisticsCenter 一个类
        variant.instrumentation.transformClassesWith(
            ARouterLogisticsClassVisitorFactory::class.java,
            InstrumentationScope.ALL
        ) {
            // 无参数
        }
        variant.instrumentation.setAsmFramesComputationMode(
            FramesComputationMode.COMPUTE_FRAMES_FOR_INSTRUMENTED_METHODS
        )
    }
}
```

### 3.6 新方案解决了哪些老问题

| 老问题 | 新方案的处理 |
| --- | --- |
| ALL `toTransform` 全量复制 class/资源 | 只读扫描，不复制非路由 class |
| 单 JAR 输出破坏增量 Dex 边界 | 只向 `CLASSES` 追加 3 个新 class，不替换已有 class 集合 |
| Instrumentation 按 JAR 处理导致拿不到全局路由 | 全局扫描放到独立 Task 中完成 |
| 用静态变量传递扫描结果不稳定 | 扫描结果由 Task 输出目录驱动，聚合类字节码直接写入输出 |
| `toGet(CLASSES)` + `toAppend(CLASSES)` 读写冲突 | 改读只读快照 `POST_COMPILATION_CLASSES` |
| `toAppend` 不能替换 `LogisticsCenter` | 用逐类 Instrumentation 只改写 `LogisticsCenter` |

### 3.7 设计边界与后续优化

需要如实说明的两个边界：

1. `ScanARouterRoutesTask` 仍然以完整 `POST_COMPILATION_CLASSES` 作为输入，目前不是 `@Incremental`，因此任意编译类变化都可能让它重新执行一次轻量遍历；它只读匹配路由包的 entry，不复制 class，所以和原来的全量复制不可同日而语。路由集合未变时，由于扫描结果经过排序、聚合类输出字节保持稳定，不会额外制造下游变化。
2. `POST_COMPILATION_CLASSES` 是编译后的只读快照，不包含其它插件在编译后追加/变换进 `CLASSES` 的类。ARouter 的路由类由编译期代码生成源码后参与编译，属于这份快照，因此当前方案适用；如果未来有插件在编译后才动态生成路由类，就需要改成模块级索引或编译器侧生成索引。

后续进一步优化方向：把每个模块的路由索引提前到编译期代码生成阶段，app 侧只合并索引，从而连全量 `POST_COMPILATION_CLASSES` 的遍历也可以省掉。

## 4. 总结

回顾一下整个演进过程：

- **AGP 7 时代**：`registerTransform` 把所有 class 交给 Transform，插件之间串行复制，性能差；
- **AGP 8 时代**：旧 Transform API 被删除，社区分成两派：
  - 只用 Instrumentation：逐类处理，拿不到全局路由信息，且静态状态不可靠；
  - `ALL + toTransform(CLASSES)`：能拿到全局信息，但要全量读取、全量写出单 JAR，构建慢、增量 Dexing 边界被破坏；
- **本人尝试的 `toGet(CLASSES) + toAppend(CLASSES)`**：看起来轻量，但在 AGP 8 下没有只读编译快照，读取和追加同一个 `CLASSES` 会循环，而且 `toAppend` 无法覆盖依赖中的 `LogisticsCenter`；
- **AGP 9 新方案**：
  1. 用 `POST_COMPILATION_CLASSES` 做全量**只读**扫描；
  2. 只生成 3 个极小的聚合类，通过 `toAppend` 追加到 `CLASSES`；
  3. 只用逐类 Instrumentation 改写 `LogisticsCenter` 一个类。

一句话总结：

> **不要把“只需要改一个类”的需求，做成“重写整个 class 集合”的工程。**

2.0.0 的价值在于，**在 AGP 9 提供的只读快照和新 Instrumentation 能力下，让 ARouter 自动注册重新回到轻量、可增量、可缓存的构建路径上**，而不是继续在 `ALL + toTransform` 的单 JAR 方案里优化拷贝速度。

## 参考

- [你的插件想适配Transform Action? 可能还早了点](https://juejin.cn/post/7190196880469393463)
- [ScopedArtifact.POST_COMPILATION_CLASSES 官方 API](https://developer.android.google.cn/reference/tools/gradle-api/9.6/com/android/build/api/artifact/ScopedArtifact.POST_COMPILATION_CLASSES)
- [ScopedArtifact.CLASSES 官方 API](https://developer.android.google.cn/reference/tools/gradle-api/9.6/com/android/build/api/artifact/ScopedArtifact.CLASSES)
- [Android Gradle 插件 API 更新](https://developer.android.google.cn/build/releases/gradle-plugin-api-updates?hl=zh-cn)
- [Hilt 2.59 使用 POST_COMPILATION_CLASSES 的提交](https://github.com/google/dagger/commit/6afd7ea5a0fb84a38f2d23c990ddbd95e728a39d)
- [Booster #498：ALL 作用域单 JAR 聚合导致增量 Dex 放大的对照实验](https://github.com/didi/booster/issues/498)
- [Booster PR #499：迁移到 AGP Instrumentation API](https://github.com/didi/booster/pull/499)
