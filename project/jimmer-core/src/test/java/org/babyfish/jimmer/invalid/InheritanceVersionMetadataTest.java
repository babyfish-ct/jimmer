package org.babyfish.jimmer.invalid;

import org.babyfish.jimmer.JimmerVersionsKt;
import org.babyfish.jimmer.meta.ImmutablePropCategory;
import org.babyfish.jimmer.meta.ImmutableType;
import org.babyfish.jimmer.meta.ModelException;
import org.babyfish.jimmer.sql.*;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

// Excluded from APT: build metadata explicitly to cover previously generated code.
public class InheritanceVersionMetadataTest {

    @Test
    public void testDirectDerivedVersion() {
        assertRejected(JoinedRoot.class, JoinedDirect.class, false);
        assertRejected(SingleRoot.class, SingleDirect.class, false);
    }

    @Test
    public void testMappedDerivedVersion() {
        assertRejected(JoinedRoot.class, JoinedMapped.class, true);
        assertRejected(SingleRoot.class, SingleMapped.class, true);
    }

    private static void assertRejected(Class<?> rootClass, Class<?> childClass, boolean mapped) {
        ImmutableType root = rootBuilder(rootClass).build();
        ImmutableType.Builder child;
        if (mapped) {
            ImmutableType versioned = builder(Versioned.class).version(-1, "version").build();
            child = builder(childClass, root, versioned).redefine("version", 2);
        } else {
            child = builder(childClass, root);
        }
        ModelException ex = assertThrows(ModelException.class, () -> {
            if (!mapped) {
                child.version(2, "version");
            }
            child.build();
        });
        assertTrue(ex.getMessage().contains("@Version must be declared or inherited by inheritance root type \"" + rootClass.getName() + "\""), ex.getMessage());
    }

    @Test
    public void testRootVersion() {
        ImmutableType root = rootBuilder(DirectVersionRoot.class).version(2, "version").build();
        ImmutableType child = builder(DirectVersionChild.class, root).build();
        assertSame(root.getVersionProp().toOriginal(), child.getVersionProp().toOriginal());
    }

    @Test
    public void testMappedRootVersion() {
        ImmutableType versioned = builder(Versioned.class).version(-1, "version").build();
        ImmutableType root = rootBuilder(MappedVersionRoot.class, versioned).redefine("version", 2).build();
        ImmutableType child = builder(MappedVersionChild.class, root).build();
        assertSame(versioned.getVersionProp(), root.getVersionProp().toOriginal());
        assertSame(versioned.getVersionProp(), child.getVersionProp().toOriginal());
    }

    @Test
    public void testExtraMappedVersion() {
        ImmutableType root = rootBuilder(DirectVersionRoot.class).version(2, "version").build();
        ImmutableType extra = builder(ExtraVersioned.class).version(-1, "revision").build();
        ModelException ex = assertThrows(ModelException.class, () -> builder(ExtraVersionChild.class, root, extra)
                .redefine("revision", 3)
                .build());
        assertTrue(ex.getMessage().contains("@Version must be declared or inherited by inheritance root type"), ex.getMessage());
    }

    private static ImmutableType.Builder rootBuilder(Class<?> type, ImmutableType... superTypes) {
        return builder(type, superTypes)
                .id(0, "id", long.class)
                .add(1, "kind", ImmutablePropCategory.SCALAR, String.class, false);
    }

    private static ImmutableType.Builder builder(Class<?> type, ImmutableType... superTypes) {
        return ImmutableType.newBuilder(JimmerVersionsKt.generationVersion(), type, Arrays.asList(superTypes), (ctx, base) -> null);
    }

}

@MappedSuperclass
interface Versioned {
    @Version int version();
}

@MappedSuperclass
interface ExtraVersioned {
    @Version int revision();
}

@Entity @Inheritance(strategy = InheritanceType.JOINED)
interface JoinedRoot {
    @Id long id();
    @Discriminator String kind();
}

@Entity interface JoinedDirect extends JoinedRoot {
    @Version int version();
}

@Entity interface JoinedMapped extends JoinedRoot, Versioned {}

@Entity @Inheritance(strategy = InheritanceType.SINGLE_TABLE)
interface SingleRoot {
    @Id long id();
    @Discriminator String kind();
}

@Entity interface SingleDirect extends SingleRoot {
    @Version int version();
}

@Entity interface SingleMapped extends SingleRoot, Versioned {}

@Entity @Inheritance(strategy = InheritanceType.JOINED)
interface DirectVersionRoot {
    @Id long id();
    @Discriminator String kind();
    @Version int version();
}

@Entity interface DirectVersionChild extends DirectVersionRoot {}

@Entity @Inheritance(strategy = InheritanceType.JOINED)
interface MappedVersionRoot extends Versioned {
    @Id long id();
    @Discriminator String kind();
}

@Entity interface MappedVersionChild extends MappedVersionRoot {}

@Entity interface ExtraVersionChild extends DirectVersionRoot, ExtraVersioned {}
