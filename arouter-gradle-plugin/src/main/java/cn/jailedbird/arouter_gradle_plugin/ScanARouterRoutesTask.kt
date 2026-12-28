package cn.jailedbird.arouter_gradle_plugin

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.Directory
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFile
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * Reads the read-only [com.android.build.api.artifact.ScopedArtifact.POST_COMPILATION_CLASSES]
 * snapshot and writes only the small route aggregator classes that are
 * appended to the project's CLASSES artifact.
 */
@CacheableTask
abstract class ScanARouterRoutesTask : DefaultTask() {

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val allDirectories: ListProperty<Directory>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val allJars: ListProperty<RegularFile>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun taskAction() {
        val index = RouteScanner.scan(
            jars = allJars.get().map { it.asFile },
            directories = allDirectories.get().map { it.asFile },
        )

        if (!index.hasLogisticsCenter) {
            throw GradleException(
                "Can not find ARouter LogisticsCenter (${ARouterNames.LOGISTICS_CENTER_FILE}). " +
                    "Make sure arouter-api is on the runtime classpath of this variant."
            )
        }

        RouteAggregatorGenerator.generate(index, outputDir.get().asFile)
        logger.lifecycle(
            "ARouter: indexed ${index.roots.size} root(s), " +
                "${index.interceptors.size} interceptor group(s), " +
                "${index.providers.size} provider group(s)."
        )
    }
}
