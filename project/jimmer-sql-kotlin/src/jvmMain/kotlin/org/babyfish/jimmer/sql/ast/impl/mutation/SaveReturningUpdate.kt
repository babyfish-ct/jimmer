package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter

class SaveReturningUpdate(
    @JvmField val discriminatorGetter: PropertyGetter?,
    @JvmField val nullGetters: List<PropertyGetter>,
    @JvmField val assignments: List<SaveAssignment>
)
