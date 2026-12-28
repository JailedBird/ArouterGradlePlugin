# ArouterGradlePlugin

This project maintains two lines:

- **1.x**: automatic bytecode instrumentation for [ARouter](https://github.com/alibaba/ARouter) on **AGP 7.4+ and AGP 8**, compatible with `com.alibaba:arouter-register`.
- **2.x**: automatic route registration for ARouter on **AGP 9.0.0+**, compatible with the existing `com.alibaba:arouter-register` configuration.

Starting with version 2.0.0, the minimum build requirements are **AGP 9.0.0 / Gradle 9.1.0**. Projects still on AGP 7.4–8.x should use version 1.0.3.

Version 2.0.0 no longer merges every project/dependency class into one JAR. Instead it:

1. reads the read-only `ScopedArtifact.POST_COMPILATION_CLASSES` (`Scope.ALL`) to find ARouter generated route classes;
2. generates three tiny aggregator classes and appends them to `ScopedArtifact.CLASSES` with `Scope.PROJECT` and `toAppend`;
3. instruments only `com.alibaba.android.arouter.core.LogisticsCenter` through AGP's per-class Instrumentation API (`AsmClassVisitorFactory`).

The existing `disableTransform` and `disableTransformWhenDebugBuild` configuration options keep their names and behavior.

The demo also includes a second module:

- `:feature` is an Android Library module that does **not** apply this plugin; it only uses ARouter KSP to generate its own route classes (`ARouter$$Root$$feature`).
- `:app` depends on `:feature` and navigates to `/feature/test` from the **Jump to Feature Module** button on the main screen.
- The target screen shows `Feature module route OK` and `from=app-main`, verifying cross-module scanning, registration and parameter injection.
