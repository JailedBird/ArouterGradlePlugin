package cn.jailedbird.arouter_gradle_plugin

open class ARouterConfig {
    /** 仅在 Debug 构建时禁用路由字节码注册（Release 仍会执行） */
    var disableTransformWhenDebugBuild: Boolean = false

    /** 完全禁用路由字节码注册（所有构建类型都不执行） */
    var disableTransform: Boolean = false
}
