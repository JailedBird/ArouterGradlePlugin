package cn.jailedbird.arouter_gradle_plugin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.objectweb.asm.ClassReader
import org.objectweb.asm.Opcodes
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.FieldInsnNode
import org.objectweb.asm.tree.MethodInsnNode
import org.objectweb.asm.tree.TypeInsnNode

class RouteAggregatorGeneratorTest {

    @Test
    fun generatesAggregatorForEachRouteKindInDeterministicOrder() {
        val routeClasses = listOf(
            "com/alibaba/android/arouter/routes/ARouter\$\$Root\$\$app",
            "com/alibaba/android/arouter/routes/ARouter\$\$Root\$\$feature",
        )

        RouteKind.entries.forEach { kind ->
            val first = RouteAggregatorGenerator.generateAggregator(kind, routeClasses)
            val second = RouteAggregatorGenerator.generateAggregator(kind, routeClasses)
            assertTrue("generation must be deterministic", first.contentEquals(second))

            val node = ClassNode()
            ClassReader(first).accept(node, 0)
            assertEquals(kind.aggregatorInternalName, node.name)
            assertEquals(listOf(kind.interfaceInternalName), node.interfaces)
            assertTrue(node.access and Opcodes.ACC_PUBLIC != 0)
            assertTrue(node.access and Opcodes.ACC_FINAL != 0)

            val constructor = node.methods.single { it.name == "<init>" }
            assertTrue(constructor.access and Opcodes.ACC_PUBLIC != 0)

            val loadInto = node.methods.single { it.name == ARouterNames.LOAD_INTO }
            assertEquals(ARouterNames.LOAD_INTO_DESCRIPTOR, loadInto.desc)
            assertTrue(loadInto.access and Opcodes.ACC_PUBLIC != 0)

            val newTypes = loadInto.instructions.toArray()
                .filterIsInstance<TypeInsnNode>()
                .filter { it.opcode == Opcodes.NEW }
                .map { it.desc }
            assertEquals(routeClasses, newTypes)

            val calls = loadInto.instructions.toArray()
                .filterIsInstance<MethodInsnNode>()
                .filter { it.name == ARouterNames.LOAD_INTO }
            assertEquals(routeClasses.size, calls.size)
            calls.forEach { call ->
                assertEquals(Opcodes.INVOKEVIRTUAL, call.opcode)
                assertTrue(call.owner in routeClasses)
                assertEquals(ARouterNames.LOAD_INTO_DESCRIPTOR, call.desc)
            }
            assertTrue(loadInto.instructions.toArray().none { it is FieldInsnNode })
        }
    }
}
