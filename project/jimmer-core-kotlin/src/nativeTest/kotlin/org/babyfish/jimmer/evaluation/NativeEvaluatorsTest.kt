package org.babyfish.jimmer.evaluation

import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi

private class EvalType(
    override val kotlinClass: KClass<*>
) : ImmutableType {
    val propMap = linkedMapOf<String, ImmutableProp>()
    private var id: ImmutableProp? = null
    override val version: String = "1"
    override val superTypes: Set<ImmutableType> get() = emptySet()
    override val draftFactory: ((DraftContext?, Any?) -> DraftSpi)? = null
    override val props: Map<String, ImmutableProp> get() = propMap
    override val idProp: ImmutableProp get() = id ?: error("no id")
    override val versionProp: ImmutableProp? = null
    override val declaredProps: Map<String, ImmutableProp> get() = propMap
    override val allTypes: Set<ImmutableType> get() = setOf(this)
    override val directDerivedTypes: Set<ImmutableType> get() = emptySet()
    override val allDerivedTypes: Set<ImmutableType> get() = emptySet()
    override val isEntity: Boolean = true
    override val isInstantiable: Boolean = true
    override val isMappedSuperclass: Boolean = false
    override val isEmbeddable: Boolean = false
    override val immutableAnnotation: Annotation? = null

    fun add(prop: ImmutableProp, isId: Boolean = false) {
        propMap[prop.name] = prop
        if (isId) id = prop
    }
}

private class EvalProp(
    override val declaringType: ImmutableType,
    override val name: String,
    override val id: PropId,
    override val category: ImmutablePropCategory,
    override val targetType: ImmutableType = declaringType
) : ImmutableProp {
    override val mappedBy: ImmutableProp? = null
    override val isMiddleTableDefinition: Boolean = false
}

private class EvalEntity(
    private val type: ImmutableType,
    private val values: Map<PropId, Any?>
) : ImmutableSpi {
    override fun __isLoaded(prop: PropId): Boolean = values.containsKey(prop)
    override fun __isLoaded(prop: String): Boolean =
        type.props[prop]?.let { values.containsKey(it.id) } ?: false
    override fun __isVisible(prop: PropId): Boolean = true
    override fun __isVisible(prop: String): Boolean = true
    override fun __get(prop: PropId): Any? = values[prop]
    override fun __get(prop: String): Any? = type.props[prop]?.let { values[it.id] }
    override fun __hashCode(shallow: Boolean): Int = values.hashCode()
    override fun __equals(obj: Any?, shallow: Boolean): Boolean = this === obj
    override fun __type(): ImmutableType = type
}

class NativeEvaluatorsTest {

    @Test
    fun testEvaluationWalksLoadedScalarsAndNestedAssociations() {
        val childType = EvalType(String::class)
        val childName = EvalProp(
            childType,
            "name",
            PropId.byIndex(0),
            ImmutablePropCategory.SCALAR
        )
        childType.add(childName, isId = true)

        val rootType = EvalType(Any::class)
        val rootId = EvalProp(rootType, "id", PropId.byIndex(0), ImmutablePropCategory.SCALAR)
        val rootName = EvalProp(rootType, "name", PropId.byIndex(1), ImmutablePropCategory.SCALAR)
        val children = EvalProp(
            rootType,
            "children",
            PropId.byIndex(2),
            ImmutablePropCategory.REFERENCE_LIST,
            childType
        )
        rootType.add(rootId, isId = true)
        rootType.add(rootName)
        rootType.add(children)

        val child1 = EvalEntity(childType, mapOf(childName.id to "c1"))
        val child2 = EvalEntity(childType, mapOf(childName.id to "c2"))
        val root = EvalEntity(
            rootType,
            mapOf(rootId.id to 1L, rootName.id to "root", children.id to listOf(child1, child2))
        )

        val visited = mutableListOf<Pair<String, Any?>>()
        val result = Evaluators.evaluate(root, StringBuilder()) { base, path ->
            visited += path.toString() to path.value
            base.append(path.prop.name).append(';')
        }
        assertEquals("id;name;children;name;name;", result.toString())
        assertEquals(
            listOf<Pair<String, Any?>>(
                "<root>.id" to 1L,
                "<root>.name" to "root",
                "<root>.children" to listOf(child1, child2),
                "<root>.children[0].name" to "c1",
                "<root>.children[1].name" to "c2"
            ),
            visited
        )
    }

    @Test
    fun testEvaluationRejectsNonImmutableArgument() {
        assertFailsWith<IllegalArgumentException> {
            Evaluators.evaluate("not-immutable", 0) { base, _ -> base }
        }
    }
}
