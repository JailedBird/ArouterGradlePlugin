package cn.jailedbird.arouter_gradle_plugin

import com.android.build.api.artifact.ScopedArtifact
import com.android.build.api.instrumentation.FramesComputationMode
import com.android.build.api.instrumentation.InstrumentationScope
import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import com.android.build.api.variant.ScopedArtifacts
import org.gradle.api.Plugin
import org.gradle.api.Project

@Suppress("unused")
class ARouterPlugin : Plugin<Project> {
    companion object {
        const val EXTENSION_CONFIG_NAME = "arouter_config"
    }

    override fun apply(project: Project) {
        // Only app modules execute route registration. Use the public plugin id
        // instead of AGP's internal AppPlugin class.
        project.plugins.withId("com.android.application") {
            project.extensions.create(EXTENSION_CONFIG_NAME, ARouterConfig::class.java)
            val androidComponents =
                project.extensions.getByType(ApplicationAndroidComponentsExtension::class.java)

            androidComponents.onVariants { variant ->
                val config = project.extensions.getByType(ARouterConfig::class.java)

                // 完全禁用路由字节码注册
                if (config.disableTransform) {
                    project.logger.lifecycle(
                        "Skip ARouter bytecode registration! (disableTransform=true) variant=${variant.name}"
                    )
                    return@onVariants
                }

                // 仅 Debug 构建时禁用
                if (config.disableTransformWhenDebugBuild && variant.name.contains("debug", ignoreCase = true)) {
                    project.logger.lifecycle(
                        "Skip ARouter bytecode registration when debug build! variant=${variant.name}"
                    )
                    return@onVariants
                }

                val scanRoutesTask =
                    project.tasks.register(
                        "${variant.name}ScanARouterRoutesTask",
                        ScanARouterRoutesTask::class.java
                    )

                // POST_COMPILATION_CLASSES is a read-only snapshot of the compiled classes.
                // Reading it here and appending the small generated aggregators to CLASSES
                // avoids consuming and transforming the whole CLASSES artifact.
                variant.artifacts.forScope(ScopedArtifacts.Scope.ALL)
                    .use(scanRoutesTask)
                    .toGet(
                        ScopedArtifact.POST_COMPILATION_CLASSES,
                        ScanARouterRoutesTask::allJars,
                        ScanARouterRoutesTask::allDirectories
                    )
                variant.artifacts.forScope(ScopedArtifacts.Scope.PROJECT)
                    .use(scanRoutesTask)
                    .toAppend(
                        ScopedArtifact.CLASSES,
                        ScanARouterRoutesTask::outputDir
                    )

                // Only LogisticsCenter is rewritten, using AGP's per-class instrumentation
                // pipeline instead of an ALL-scope single-JAR transformation.
                variant.instrumentation.transformClassesWith(
                    ARouterLogisticsClassVisitorFactory::class.java,
                    InstrumentationScope.ALL
                ) {
                    // No instrumentation parameters are needed.
                }
                variant.instrumentation.setAsmFramesComputationMode(
                    FramesComputationMode.COMPUTE_FRAMES_FOR_INSTRUMENTED_METHODS
                )
            }
        }
    }
}
