# ArouterGradlePlugin

[![GitHub stars](https://img.shields.io/github/stars/JailedBird/ArouterGradlePlugin.svg)](https://github.com/JailedBird/ArouterGradlePlugin/stargazers) [![GitHub forks](https://img.shields.io/github/forks/JailedBird/ArouterGradlePlugin.svg)](https://github.com/JailedBird/ArouterGradlePlugin/network/members) [![GitHub issues](https://img.shields.io/github/issues/JailedBird/ArouterGradlePlugin.svg)](https://github.com/JailedBird/ArouterGradlePlugin/issues) [![GitHub license](https://img.shields.io/github/license/JailedBird/ArouterGradlePlugin.svg)](https://github.com/JailedBird/ArouterGradlePlugin/blob/master/LICENSE)

## 简介

本插件同时维护 1.x 和 2.x：

- **1.x**：本插件可实现 AGP 7.4+ 和 AGP 8 下 [ARouter](https://github.com/alibaba/ARouter) 框架自动化插桩，使用方法和 `com.alibaba:arouter-register` 完全一致，无缝替换；
- **2.x**：本插件可实现 **AGP 9.0.0+** 下 ARouter 框架自动化注册，使用方法和 `com.alibaba:arouter-register` 基本一致，配置项保持兼容。



## 更新说明

2026/12/28，更新 2.0.0，适配 AGP 9，重构注册方案并显著提升编译速度

- **编译提速 / 增量构建优化**：移除 `ALL + toTransform(CLASSES)` 全量单 JAR 方案，改为 `POST_COMPILATION_CLASSES` 只读扫描（覆盖 app、子模块和外部依赖）、路由聚合类 `toAppend(CLASSES)` 与仅 `LogisticsCenter` 的单类 Instrumentation；不再全量复制 class 和资源，保留增量 Dexing 边界，避免修改一个类导致大 JAR 重新进入 DEX 流程；
- 构建要求：**AGP 9.0.0+、Gradle 9.1+**；AGP 7.4–8.x 请继续使用 1.0.3；
- 开启 minify/R8 时需保留 ARouter 反射实例化所需的无参构造器，详见 [混淆配置](#混淆配置)；
- 详细原理、方案对比与设计取舍见 [博客：AGP 9 ARouter 编译提速](https://juejin.cn/post/7724246744178933794)。

2026/01/12，更新 支持Java21  [`1.0.3`]

- 说明：感谢 [jjjjjjava](https://github.com/jjjjjjava)  提交对 Java21的PR [https://github.com/JailedBird/ArouterGradlePlugin/pull/16](https://github.com/JailedBird/ArouterGradlePlugin/pull/16) 修复，升级对应ASM版本 & Java支持版本，有需求的朋友可以先试试 1.0.3 版本；

  

2025/03/24，更新

- 说明：[issue 5](https://github.com/JailedBird/ArouterGradlePlugin/issues/5) 修复，解决多个Transform插件编译错误，并在demo工程中更新AGP8.1示例；
- 根因：宿主工程中低版本AGP存在bug，导致多个issue5中的多插件输出目录相同，产生写入冲突；
- 解决：宿主工程升级到AGP8.1+, 多个transform的产物生成目录会根据taskName自动区分，完成修复；
- 特别说明：仅需更新宿主工程AGP，无需更新此插件；



最新版本1.0.2, 修复和优化

- debug阶段支持禁用插桩
- ASM5->ASM7
- 新增混淆规则配置 （需要手动配置）

为了不影响篇幅，请到最底部查阅详细内容；



## 混淆配置

开启 `minifyEnabled = true` / R8 后，ARouter 会通过 `RouteMeta` 中的类名反射实例化 Provider 和内部服务：

```java
clazz.getConstructor().newInstance();
```

如果 R8 删除了这些类的无参构造器，运行时会报：

```text
Init provider failed!
java.lang.NoSuchMethodException: ...<init> []
```

请在 app 的混淆规则中加入：

```proguard
# ARouter 基础保留规则
-keep public class com.alibaba.android.arouter.routes.**{*;}
-keep public class com.alibaba.android.arouter.facade.**{*;}
-keep class * implements com.alibaba.android.arouter.facade.template.ISyringe{*;}
-keep interface * implements com.alibaba.android.arouter.facade.template.IProvider

# 用户自定义的 IProvider 实现
-keep class * implements com.alibaba.android.arouter.facade.template.IProvider {
    public <init>();
}

# ARouter 内部服务，通过反射实例化
-keep class com.alibaba.android.arouter.core.AutowiredServiceImpl {
    public <init>();
}
-keep class com.alibaba.android.arouter.core.InterceptorServiceImpl {
    public <init>();
}

# 避免 TypeWrapper 的匿名子类被混淆后丢失泛型信息
-keep class ** extends com.alibaba.android.arouter.facade.model.TypeWrapper { *; }
```



## 导入方法

插件发布在 [ArouterPlugin](https://plugins.gradle.org/plugin/io.github.JailedBird.ARouterPlugin) ，点开即可查阅最全面的插件导入方式；

**Koltin**

Using the [plugins DSL](https://docs.gradle.org/current/userguide/plugins.html#sec:plugins_block):

```kotlin
plugins {
    id("io.github.JailedBird.ARouterPlugin") version "2.0.0"
}
```

Using [legacy plugin application](https://docs.gradle.org/current/userguide/plugins.html#sec:old_plugin_application):

```kotlin
buildscript {
    repositories {
        gradlePluginPortal()
    }
    dependencies {
        classpath("io.github.JailedBird:arouter-gradle-plugin:2.0.0")
    }
}

apply(plugin = "io.github.JailedBird.ARouterPlugin")
```

**Grovvy**

Using the [plugins DSL](https://docs.gradle.org/current/userguide/plugins.html#sec:plugins_block):

```groovy
plugins {
  id "io.github.JailedBird.ARouterPlugin" version "2.0.0"
}
```

Using [legacy plugin application](https://docs.gradle.org/current/userguide/plugins.html#sec:old_plugin_application):

```groovy
buildscript {
  repositories {
    gradlePluginPortal()
  }
  dependencies {
  classpath "io.github.JailedBird:arouter-gradle-plugin:2.0.0"
  }
}

apply plugin: "io.github.JailedBird.ARouterPlugin"
```



## 2.0.0 实现原理

1. `ScanARouterRoutesTask` 通过 `ScopedArtifacts.Scope.ALL` 读取只读的 `ScopedArtifact.POST_COMPILATION_CLASSES`；
2. 只遍历 `com/alibaba/android/arouter/routes/` 下的 class，识别 `IRouteRoot`、`IInterceptorGroup`、`IProviderGroup` 实现，不复制其它 class 或资源；
3. 生成 3 个聚合类到 `cn.jailedbird.arouter.generated`，通过 `Scope.PROJECT + toAppend(ScopedArtifact.CLASSES, ...)` 追加，不读写同一个 `CLASSES` 产物；
4. 通过 `variant.instrumentation.transformClassesWith(...)` 只对 `com.alibaba.android.arouter.core.LogisticsCenter` 插桩，在 `loadRouterMap()` 返回前调用 `registerRouteRoot`、`registerInterceptor`、`registerProvider` 注册聚合类；
5. 聚合类在 `loadInto()` 中直接实例化扫描到的路由类，避免全量 class 变换，同时保留 ARouter 原有 `registerByPlugin=true` 的逻辑。

`disableTransform` / `disableTransformWhenDebugBuild` 仍然可用：关闭注册后，ARouter 会回退到原生 Dex 扫描。`disableTransformWhenDebugBuild=true` 可以避免 Debug 构建产生该插件任务。

## Demo 多模块验证

Demo 中包含两个模块：

- `:app`：应用模块，应用本插件，提供 `/app/MainActivity` 和 `/app/SecondActivtiy`；
- `:feature`：Android Library 模块，不应用本插件，只通过 ARouter KSP 生成自己的路由类和 `ARouter$$Root$$feature`；
- `:app` 通过 `implementation(project(":feature"))` 依赖该模块；
- 主界面点击 **Jump to Feature Module**，路由到 `/feature/test`，并传递参数 `from=app-main`；
- 目标页显示 `Feature module route OK` 和 `from=app-main`，即表示跨模块路由扫描、注册和参数注入均正常。

`debugScanARouterRoutesTask` 的日志应显示 `indexed 3 root(s)`（app、arouter-api、feature 各一个 Root）。



## 更新说明

### 1.0.2 更新内容

1、 解决[issue7](https://github.com/JailedBird/ArouterGradlePlugin/issues/7) debug阶段编译慢的问题；宿主模块启用如下配置，可避免在debug的变体下进行插桩，此时会通过Arouter原生遍历dex寻找路由文件，首次启动慢，之后会保存在SP中，速度应该还可以接受；缺点是路由表表更，需要清除应用数据才能生效；默认关闭，推荐开启（毕竟大项目编译非常慢）；

```
arouter_config {
    disableTransformWhenDebugBuild = true
}
```



2、 字节码插桩从ASM5升级到ASM7，解决 [issue6](https://github.com/JailedBird/ArouterGradlePlugin/issues/6) 其实我暂时没弄懂这个原理，只是改了插桩API的这个ASM版本参数；

3、 重要：demo添加混淆规则！ 分支 [bugfix/agp8.2.2_runtime_error](https://github.com/JailedBird/ArouterGradlePlugin/tree/bugfix/agp8.2.2_runtime_error)  实验发现AGP 8.2.2启用混淆minify后，貌似 会把 TypeWrapper的匿名内部类从泛型ParameterizedType混淆为Class，导致类型转换报错；

```
public class TypeWrapper<T> {
    protected final Type type;

    protected TypeWrapper() {
        Type superClass = getClass().getGenericSuperclass();

        type = ((ParameterizedType) superClass).getActualTypeArguments()[0];
    }

    public Type getType() {
        return type;
    }
}
```

导致对象注入时候，类型解析抛出异常；

```
    if(serializationService != null) {
      val res = substitute.intent?.extras?.getString("list")
      if(!res.isNullOrEmpty()) {
        val typeWrapper = object : TypeWrapper<MutableList<String>>(){}
        serializationService?.parseObject<MutableList<String>>(res, typeWrapper.type)?.let{
            	substitute.list = it
            }
      }
    }
```

添加如下混淆即可：【没出现问题，不加也行】

```
# 避免继承自TypeWrapper的匿名内部类(获取泛型T对应的Type)被混淆 导致Type获取失败
# Caused by: java.lang.ClassCastException: java.lang.Class cannot be cast to java.lang.reflect.ParameterizedType
# at com.alibaba.android.arouter.facade.model.TypeWrapper.<init>(TypeWrapper.java:19)
# 这种情况下 就是匿名内部类被混淆导致 getClass().getGenericSuperclass() 从ParameterizedType变为Class从而导致Type类型转换异常
-keep class ** extends com.alibaba.android.arouter.facade.model.TypeWrapper { *; }
```





## 参考文献

- https://docs.gradle.org/

- https://github.com/android/gradle-recipes

- [ScopedArtifact.POST_COMPILATION_CLASSES](https://developer.android.google.cn/reference/tools/gradle-api/9.6/com/android/build/api/artifact/ScopedArtifact.POST_COMPILATION_CLASSES)

- [ScopedArtifact.CLASSES](https://developer.android.google.cn/reference/tools/gradle-api/9.6/com/android/build/api/artifact/ScopedArtifact.CLASSES)

- [Android Gradle 插件 API 更新](https://developer.android.google.cn/build/releases/gradle-plugin-api-updates?hl=zh-cn)

- [你的插件想适配Transform Action? 可能还早了点](https://juejin.cn/post/7190196880469393463)

- [Transform API 废弃了，路由插件怎么办？](https://juejin.cn/post/7222091234100330554)

## 最后

相关文档见[issue1](https://github.com/JailedBird/ArouterGradlePlugin/issues/1)，如果对您有帮助，请点亮star支持作者😘
