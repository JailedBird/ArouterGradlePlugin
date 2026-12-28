package cn.jailedbird.arouter_gradle_plugin

import com.android.build.api.instrumentation.AsmClassVisitorFactory
import com.android.build.api.instrumentation.ClassContext
import com.android.build.api.instrumentation.ClassData
import com.android.build.api.instrumentation.InstrumentationParameters
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

/**
 * Instruments exactly one class from the `arouter-api` dependency:
 * [com.alibaba.android.arouter.core.LogisticsCenter]. All route list handling
 * happens in the generated aggregator classes appended to CLASSES.
 */
abstract class ARouterLogisticsClassVisitorFactory :
    AsmClassVisitorFactory<InstrumentationParameters.None> {

    override fun isInstrumentable(classData: ClassData): Boolean {
        return classData.className == ARouterNames.LOGISTICS_CENTER.replace('/', '.')
    }

    override fun createClassVisitor(
        classContext: ClassContext,
        nextClassVisitor: ClassVisitor,
    ): ClassVisitor {
        return LogisticsCenterClassVisitor(
            instrumentationContext.apiVersion.get(),
            nextClassVisitor,
        )
    }
}

internal class LogisticsCenterClassVisitor(
    api: Int,
    nextClassVisitor: ClassVisitor,
) : ClassVisitor(api, nextClassVisitor) {

    private var seenLogisticsCenter = false
    private var instrumentedLoadRouterMap = false

    override fun visit(
        version: Int,
        access: Int,
        name: String?,
        signature: String?,
        superName: String?,
        interfaces: Array<String>?,
    ) {
        seenLogisticsCenter = name == ARouterNames.LOGISTICS_CENTER
        super.visit(version, access, name, signature, superName, interfaces)
    }

    override fun visitMethod(
        access: Int,
        name: String,
        descriptor: String,
        signature: String?,
        exceptions: Array<String>?,
    ): MethodVisitor {
        val methodVisitor =
            super.visitMethod(access, name, descriptor, signature, exceptions)
        if (name == ARouterNames.LOAD_ROUTER_MAP &&
            descriptor == ARouterNames.LOAD_ROUTER_MAP_DESCRIPTOR
        ) {
            instrumentedLoadRouterMap = true
            return LoadRouterMapMethodVisitor(api, methodVisitor)
        }
        return methodVisitor
    }

    override fun visitEnd() {
        if (seenLogisticsCenter && !instrumentedLoadRouterMap) {
            throw IllegalStateException(
                "ARouter ${ARouterNames.LOGISTICS_CENTER}.${ARouterNames.LOAD_ROUTER_MAP}()V " +
                    "was not found. This ARouter version is not supported by the plugin."
            )
        }
        super.visitEnd()
    }
}

internal class LoadRouterMapMethodVisitor(
    api: Int,
    nextMethodVisitor: MethodVisitor,
) : MethodVisitor(api, nextMethodVisitor) {

    private var alreadyInstrumented = false

    override fun visitTypeInsn(opcode: Int, type: String) {
        if (opcode == Opcodes.NEW &&
            RouteKind.entries.any { it.aggregatorInternalName == type }
        ) {
            alreadyInstrumented = true
        }
        super.visitTypeInsn(opcode, type)
    }

    override fun visitInsn(opcode: Int) {
        if (opcode == Opcodes.RETURN && !alreadyInstrumented) {
            RouteKind.entries.forEach { kind ->
                super.visitTypeInsn(Opcodes.NEW, kind.aggregatorInternalName)
                super.visitInsn(Opcodes.DUP)
                super.visitMethodInsn(
                    Opcodes.INVOKESPECIAL,
                    kind.aggregatorInternalName,
                    "<init>",
                    "()V",
                    false,
                )
                super.visitMethodInsn(
                    Opcodes.INVOKESTATIC,
                    ARouterNames.LOGISTICS_CENTER,
                    kind.registerMethodName,
                    kind.registerDescriptor,
                    false,
                )
            }
        }
        super.visitInsn(opcode)
    }

    override fun visitMaxs(maxStack: Int, maxLocals: Int) {
        // Keep the method valid even if frame/maxs recomputation is disabled.
        super.visitMaxs(maxStack + 2, maxLocals)
    }
}
