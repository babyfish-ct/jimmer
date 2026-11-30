package org.babyfish.jimmer.impl.util;

import org.babyfish.jimmer.meta.ImmutableProp;
import org.babyfish.jimmer.meta.ImmutableType;
import org.babyfish.jimmer.model.Book;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.lang.ref.WeakReference;

public class CacheLifecycleTest {

    @Test
    public void testTypeCacheDoesNotRetainCreatorOwner() throws Exception {
        assertCollected(useCache(true));
    }

    @Test
    public void testPropCacheDoesNotRetainCreatorOwner() throws Exception {
        assertCollected(useCache(false));
    }

    private static WeakReference<Owner> useCache(boolean typeCache) {
        Owner owner = new Owner();
        ImmutableType type = ImmutableType.get(Book.class);
        if (typeCache) {
            Assertions.assertSame(owner.typeCache.get(type), owner.typeCache.get(type));
        } else {
            ImmutableProp prop = type.getProp("name");
            Assertions.assertSame(owner.propCache.get(prop), owner.propCache.get(prop));
        }
        return new WeakReference<>(owner);
    }

    private static void assertCollected(WeakReference<?> reference) throws Exception {
        for (int attempt = 0; attempt < 20 && reference.get() != null; attempt++) {
            System.gc();
            Thread.sleep(50);
        }
        Assertions.assertNull(reference.get(), "Cache creator owner retained by the key class");
    }

    private static class Owner {

        private final TypeCache<Object> typeCache = new TypeCache<>(this::create);

        private final PropCache<Object> propCache = new PropCache<>(this::create);

        private Object create(Object key) {
            return new Object();
        }
    }
}
