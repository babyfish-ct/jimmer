package org.babyfish.jimmer.json

import java.lang.ref.WeakReference
import java.util.WeakHashMap

/** Creates codecs by implementation class and supplies the default for calls without a codec. */
object JsonCodecs {

    private const val JACKSON_3_CODEC = "org.babyfish.jimmer.jackson.v3.JsonCodecV3"

    private const val JACKSON_2_CODEC = "org.babyfish.jimmer.jackson.v2.JsonCodecV2"

    // A mapper can retain its application's model classes, and through them its class loader.
    private val DEFAULT_CODECS = WeakHashMap<ClassLoader?, WeakReference<JsonCodec>>()

    @Volatile
    private var localDefault: JsonCodec? = null

    @JvmStatic
    fun create(className: String): JsonCodec =
        create(className, contextClassLoader())

    /** Loads the named implementation from the caller's plugin or processor classpath. */
    @JvmStatic
    fun create(className: String, loader: ClassLoader?): JsonCodec {
        try {
            return Class.forName(className, false, loader)
                .asSubclass(JsonCodec::class.java)
                .getConstructor()
                .newInstance()
        } catch (ex: ReflectiveOperationException) {
            throw failure(className, ex)
        } catch (ex: ClassCastException) {
            throw failure(className, ex)
        } catch (ex: LinkageError) {
            throw failure(className, ex)
        }
    }

    private fun failure(className: String, ex: Throwable): IllegalStateException =
        IllegalStateException(
            "Cannot create JSON codec \"$className\". " +
                "Specify a JsonCodec implementation with a public no-argument constructor.",
            ex
        )

    /** Returns the default Jackson codec visible to the current thread's context class loader. */
    @JvmStatic
    fun defaultCodec(): JsonCodec {
        val loader = contextClassLoader()
        val codec = localDefault
        if (loader === JsonCodecs::class.java.classLoader && codec != null) {
            return codec
        }
        return getOrCreateDefault(loader)
    }

    @Synchronized
    private fun getOrCreateDefault(loader: ClassLoader?): JsonCodec {
        if (loader === JsonCodecs::class.java.classLoader) {
            if (localDefault == null) {
                localDefault = createDefault(loader)
            }
            return localDefault!!
        }
        val ref = DEFAULT_CODECS[loader]
        val codec = ref?.get()
        if (codec != null) {
            return codec
        }
        val created = createDefault(loader)
        DEFAULT_CODECS[loader] = WeakReference(created)
        return created
    }

    private fun contextClassLoader(): ClassLoader? {
        val loader = Thread.currentThread().contextClassLoader
        val localLoader = JsonCodecs::class.java.classLoader
        if (loader != null && loader !== localLoader) {
            try {
                if (loader.loadClass(JsonCodec::class.java.name) === JsonCodec::class.java) {
                    return loader
                }
            } catch (ex: ClassNotFoundException) {
                // The context loader can be used solely for locating schema resources.
            }
        }
        return localLoader
    }

    private fun createDefault(loader: ClassLoader?): JsonCodec {
        if (isPresent("tools.jackson.databind.ObjectMapper", loader) &&
            isPresent(JACKSON_3_CODEC, loader)
        ) {
            return create(JACKSON_3_CODEC, loader)
        }
        if (isPresent("com.fasterxml.jackson.databind.ObjectMapper", loader) &&
            isPresent(JACKSON_2_CODEC, loader)
        ) {
            return create(JACKSON_2_CODEC, loader)
        }
        throw IllegalStateException(
            "No default Jackson codec is available. Pass a JsonCodec explicitly or install a Jimmer Jackson adapter."
        )
    }

    private fun isPresent(className: String, loader: ClassLoader?): Boolean {
        try {
            Class.forName(className, false, loader)
            return true
        } catch (ex: ClassNotFoundException) {
            return false
        }
    }
}
