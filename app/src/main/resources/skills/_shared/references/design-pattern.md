# Design model interview focus

## Create
- Single case pattern: Hungry/Labour/DCL/static internal class/list of examples, why DCL volatile, e.g. reflective/sequencing.
- Plant model: simple factory-plant approach abstract factory, progressive expression of the principle of closure.
- Builder mode: Unlike factory mode, chain call scene (Lombok @Builder).

## Structure
- Proxy mode: JDK Dynamic Agent vs CGLIB, Spring AOP Default Selection Policy.
- Adaptor mode: ACQVs object adapter, slf4J log front appliance.
- Decorator mode: Differentiation from proxy mode, the dress chain of Java I/O stream.

## Behavioural type
- Observer mode: JDK Observable (deactivated) vs event driver, Spring Event mechanism.
- Strategy model: eliminate if-else, combine the factory or Spring to achieve the strategic path.
- The chain of responsibility model: Servlet Filter / Spring Interceptor / Netty Pipeline.
- Templates methodological mode: Spring AbstractApplicationContext#refresh.
- Status mode: Differentiate from strategy mode (state internal conversion vs external switch).

## Principles of design
- The SOLID principles are reflected in the code, with emphasis on closing principles and reliance inverted.
- Synthetic/polymeric reuse vs. Reuse.

## Design mode of the framework
- Spring: Single case (Bean default), factory (BeanFactory), agent (AOP), observer (Event), template method (JdbcTemplate).
- JDK: The Actor, the Decorator (I/O), the adaptor (Arrays.aslist).
- MyBatis: Agent Proxy, Template Method (BaseExecuto).

## Interview trail template
- Where did you use the design model for your project? Why did you choose this model?
- If this mode is not used, what would the code become?
- What's the disadvantage of this model? What's the wrong scene?
