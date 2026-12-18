package space.controlnet.ae2federation.compat;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Compatibility tests of one addon. A modpack profile names the addon's group, but a later release of the pack may drop
 * the addon; {@link ProductionGameTestRunner} then skips these tests instead of failing them.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@interface NeedsMod {
    /** The addon's mod id. */
    String value();
}
