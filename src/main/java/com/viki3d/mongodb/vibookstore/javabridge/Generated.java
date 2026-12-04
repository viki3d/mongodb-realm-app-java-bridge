package com.viki3d.mongodb.vibookstore.javabridge;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Custom annotation. Needed to set the RetentionPolicy as CLASS to able for JaCoCo to see it.
 */
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface Generated {

}
