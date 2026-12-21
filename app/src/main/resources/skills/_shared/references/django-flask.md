# Django/Flask Interview Focus (Framework + ORM + Deployment)

## Frame Positioning & Contrast
- Django: Wholehouse framework (ORM/Admin/Auth/Templace in), "betteries included" philosophy, suitable for fast delivery.
- Flask: Microframe (route+template engine core), expanding eco-flexible and adapted to customization and microservices.
- Options: Fast MVP/ Content Management Selection Django, API Services/Microservices/In-Set Selection Flask.
- FastaPI: Astrotrotrogen, Pydantic type verification, Auto-generated OpenaPI documents, suitable for new items.

## Life cycle of the request
- Django: URLconf route Middleware chain View function/class Template/JSON response  Middleware chain (reverse return).
- Flask: Werkzeug WSGI route & before_request hook &View function & after_request hooks responding.
- Intermediate pieces/tacks: authentication injection, request log, unusual capture, database services management.
- Context of request: Django (request/ response object pass), Flask (thread-local) `g` Object/Application context).

## ORM & Query Optimisation
- Django ORM: QuerySet Inert Rendering,`select_related`(JOIN, 1/outline)vs `prefetch_related`(Second query, more pairs).
- N+1 problem: triggering laziness loading in loops as `select_related`/`prefetch_related` Bulk preloads.
- Flask-SQLAlchemy: Session Management, eiger laying (`joinedload`/`subqueryload`), lot operations.
- Query optimization:`only()`/`defer()` Delay loading field,`bulk_create` Batch Insert,`iterator()` Fluid read large results set.

## Accreditation, competence and security
- Django Auth: User Model,`authenticate`/`login`/`logout` Process, Parliamentary/Group permissions system.
- Token Certification: JWT (djangorestframework-simplejwt)/DRF TokenAuthentation.
- Security protection: CSRF Token (Django-in-house), XSS transposition (auto-translation of templates), SQL injection (ORM parameterization), CORS configuration.
- Password storage: Django uses PBKDF2+salt to configure bcrypt/argon2.

## Cache & Performance
- Django Cache Frame:`@cache_page` Decorator, cache backend (Redis/Memcached/local memory).
- Flask Cache: Flask-Caching Extension,`@cached` Decorator, Jinja2 Snippet Cache.
- Database query cache:`QuerySet.cache()`, manual cache strategy, cache failure and consistency.
- Static file: Django Collectstatic + CDN, Flask Static File Service (in production environment Nginx).

## Deployment and transportation
- WSGI (Sync): Gunicorn/ uWSGI, more Worker process + preload + elegant reboot.
- ASGI (Agriculture): Uvicorn/Daphne, support WebSocket and async view.
- Containerization: Docker multi-stage construction, environmental variable management, health check endpoints.
- Monitoring: Sentry Unusual Capture, Prometheus Indicator Exposure, Log Structured Output (JSON logging).

## Interview trail template
- How did you find out about Django ORM's N+1 problem? How did you solve it?
- How did the context of the Plask work out? Is multilined and secure?
- You're using WSGI for the project or ASGI? Why? What's the bottleneck?
- How do you check a connection on the line that suddenly slows down from the frame?
