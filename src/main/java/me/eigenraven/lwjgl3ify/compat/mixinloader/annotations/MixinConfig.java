package me.eigenraven.lwjgl3ify.compat.mixinloader.annotations;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface MixinConfig {

    String name();

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    @interface MixinToggle {

        String earlyMixin() default "";

        String lateMixin() default "";

        boolean defaultValue();
    }

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    @Repeatable(CompatHandlingContainer.class)
    @interface CompatHandling {

        String modid();

        String modName() default "";

        String targetVersionRange() default "";

        boolean desired();

        boolean disableMixin() default true;

        boolean warnIngame() default true;

        String reason() default "Undefined";
    }

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    @interface CompatHandlingContainer {

        CompatHandling[] value();
    }
}
