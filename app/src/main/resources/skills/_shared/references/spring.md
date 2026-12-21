# Spring, the interview point.

## IoC and Bean
- IoC solves the problem: decoupling object creation and dependency management.
- `@Component` vs `@Bean`: declaration, proxy, third party pool.
- `@Autowired` vs `@Resource`: by type vs by name, priority rule.
- The tectonic infusion vs Setter in vs field infuse: non-transform, circulator dependency, test friendship.
- Bean Field (singleton/prototype/request/session), Line Security Analysis.
- Bean Life Cycle: Empirical properties injected into Aware — Initialization and destruction, various stages of extension.

## AOP
- Core concept: Clan/cut/notification/link point.
- Spring AOP vs AspectJ: Dynamic Agent vs. Built, different performances from functionality.
- Notification type: @Before/@AfterReturning/@AftThrowing/@Around.
- AOP invalid cause and solution (AopContext/exposeProxy) is used internally.

## Spring MVC
- DespatcherServlet workflow: HandlerMapping & HandlerAdapter &ViewResolver.
- Uniform anomaly treatment: @ControllerAdvice+ @ExceptHandler.
- Interceptor vs filter: timing of execution and application.

## Service
- Statement services: @Transactional Properties (propagation/isolation/rollbackFor).
- Seven communication behaviours: use of sites such as REQUIRED/REQUIRES_NEW/NESTED.
- The event was not effective: the same type of internal call, non-public method, abnormally swallowed, amorous.

## Cycle Dependence
- Third-level cache resolution seter infusion cycle dependency: singleton Objects/ararySingletonObjects/singletonActores.
- The tectonic loop dependency cannot be automatically solved, if @Lazy.
- SpringBoot 2.6+ Default prohibition of cycle dependency.

## Spring Boot
- Autoconfigurer: @SpringBootApplication @EnableAutoConfigurationspring.factories/Imports.
- Conditional assembly: @ConditionalOnClass/ @ConditionalOnMissingBean et al.
- Profile loading priority: profiles > yaml > environment variable > command line parameters.

## Interview trail template
- @Transactional Could it be effective with the primate method? Why?
- How to customize a Spring Boot Starter?
- Spring AOP, what did you do with your project? What pits did you meet?
