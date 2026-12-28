package cn.jailedbird.arouter_gradle_plugin

/**
 * Names shared by the route scanner, the generated aggregators and the
 * [com.alibaba.android.arouter.core.LogisticsCenter] instrumentation.
 */
internal object ARouterNames {
    const val LOGISTICS_CENTER = "com/alibaba/android/arouter/core/LogisticsCenter"
    const val LOGISTICS_CENTER_FILE = "$LOGISTICS_CENTER.class"
    const val LOAD_ROUTER_MAP = "loadRouterMap"
    const val LOAD_ROUTER_MAP_DESCRIPTOR = "()V"

    const val ROUTER_PACKAGE = "com/alibaba/android/arouter/routes/"

    const val I_ROUTE_ROOT =
        "com/alibaba/android/arouter/facade/template/IRouteRoot"
    const val I_INTERCEPTOR_GROUP =
        "com/alibaba/android/arouter/facade/template/IInterceptorGroup"
    const val I_PROVIDER_GROUP =
        "com/alibaba/android/arouter/facade/template/IProviderGroup"

    const val GENERATED_PACKAGE = "cn/jailedbird/arouter/generated"
    const val ROOT_AGGREGATOR = "$GENERATED_PACKAGE/ARouterAutoRegisterRoot"
    const val INTERCEPTOR_AGGREGATOR =
        "$GENERATED_PACKAGE/ARouterAutoRegisterInterceptors"
    const val PROVIDER_AGGREGATOR =
        "$GENERATED_PACKAGE/ARouterAutoRegisterProviders"

    const val REGISTER_ROUTE_ROOT = "registerRouteRoot"
    const val REGISTER_INTERCEPTOR = "registerInterceptor"
    const val REGISTER_PROVIDER = "registerProvider"

    const val LOAD_INTO = "loadInto"
    const val LOAD_INTO_DESCRIPTOR = "(Ljava/util/Map;)V"
}
