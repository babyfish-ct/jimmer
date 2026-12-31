package org.babyfish.jimmer.sql.event

fun interface AssociationListener {

    fun onChange(e: AssociationEvent)
}
