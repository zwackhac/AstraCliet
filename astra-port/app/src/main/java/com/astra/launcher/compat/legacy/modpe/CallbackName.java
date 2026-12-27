package com.astra.launcher.compat.legacy.modpe;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Annotation used by the historical ModPE callback bridge. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface CallbackName {
    String name();
    String[] args() default {};
    boolean prevent() default false;
}
