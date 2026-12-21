package interview.guide.common.annotation;

import interview.guide.common.aspect.RateLimitAspect;

import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Limit Flow Note
 * Flow limit control for method level, which supports repeated annotation of the achievement of multiple dimensions of independent stream
 * <p>
 * Each annotated example represents a separate stream rule with a separate count/interval/timeUnit configuration.
 * More than one @RateLimit can be marked in the same way, and all rules must be passed to allow requests.
 * <p>
 * Example:
 * <pre>
 * &#64;RateLimit(dimension = Dimension.GLOBAL, count = 100)
 * &#64;RateLimit(dimension = Dimension.IP, count = 5)
 * public Result query() { ... }
 * </pre>
 *
 * @see RateLimitAspect
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Repeatable(RateLimit.Container.class)
public @interface RateLimit {

    /**
     * Flow-limited dimensions
     */
    enum Dimension {
        /**
         * Full limit stream: Uniform limit flow for all requests
         */
        GLOBAL,
        /**
         * IP Stream: Limited by Client IP Address
         */
        IP,
        /**
         * User-limited stream: by user-ID-limited stream
         */
        USER
    }

    /**
     * Limit Current Dimensions
     * Each note example corresponds to a dimension, and multiple rules are achieved by repeating notes
     *
     * @return Limit Current Dimensions
     */
    Dimension dimension() default Dimension.GLOBAL;

    /**
     * Maximum number of requests allowed in the specified time window
     * For example: Count = 10, interval = 1, timeUnit = MINUTES means maximum 10 times per minute
     *
     * @return Total number of medals
     */
    double count();

    /**
     * Time window size
     * Default 1
     *
     * @return Time Window
     */
    long interval() default 1;

    /**
     * Time units
     * Default is seconds, which is default "count times per second"
     *
     * @return Time units
     */
    TimeUnit timeUnit() default TimeUnit.SECONDS;

    /**
     * Waiting for the timeout for the medal
     * If set to 0, you do not wait, you get the token, you reject it.
     * If greater than 0, try to wait for the specified time to get the medal
     *
     * @return Timeout
     */
    long timeout() default 0;

    /**
     * Degrade method name
     * Call a specified method for downgrading when a limited flow triggers
     * Downgrade method support:
     * 1. No method of participation
     * 2. Method fully aligned with the original methodology parameter list
     * Downgrade method must be in the same class, return value type compatible with the original method
     * If empty string, drop the LateLimitExpected Exption anomaly
     *
     * @return Degrade method name
     */
    String fallback() default "";

    /**
     * Time units
     */
    enum TimeUnit {
        MILLISECONDS, SECONDS, MINUTES, HOURS, DAYS
    }

    /**
     * Repeatable note on the container
     */
    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @interface Container {
        RateLimit[] value();
    }
}
