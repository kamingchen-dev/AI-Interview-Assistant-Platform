# Browser Principles interview focus (Render + Cache + Security + Performance)

## Render Waterline
- Key Rendering Paths: HTML DOM Tree, CSS CSSOM Tree, Combination Render Tree Layouts, Synthesis.
- DOMContent Loaded vs load: DOM parsed completes the loading of all resources vs, CSS blocked DOM rendering but not squeamish resolution.
- `<script>` Block: Default block DOM parsing,`async`(Down download and immediately executed)vs `defer`(DOM parsing and executing).
- Synthetic layer optimization:`transform`/`opacity` Triggers GPU synthesis, skips layout and draws.

## Browser Cache
- Strong cache:`Cache-Control`(max-age/no-cache/no-store) over `Expires`.
- Consultation cache:`ETag`/`If-None-Match` vs `Last-Modified`/`If-Modified-Since`- 304, come in.
- Cache position priority: Service Worker  Memory Cache  Disk Cache  Push Cache.
- CDN Cache Policy: Return mechanism, Cache Hit, Preheat and Refresh.

## Networks and protocols
- HTTP/1.1: Sustained Connection (PT)`Connection: keep-alive`The ducts are not working.
- HTTP/2: Multi-circuit reuse, head compression (HPACK), server delivery, binary partitioning.
- HTTP/3 (QUIC): Based on UDP, 0-RTT connections, solve team head blockages.
- HTTPS: TLS Handhake Process (Certificate Verify key consultation = symmetrically encrypted communication), session repeat.

## Security
- XSS: Storage/Reflexion/DOM, Defence (Transit, CSP, HttpOnly Cookie).
- CSW: Forger requests for defence against proven identity (SameSite Cookie, CSRF Token, Referer check).
- CORS: Simple request vs pre-test request (OPTIONS),`Access-Control-Allow-Origin` Waiting for the headline.
- CSP (Content-Security-Policy): White List limited resources loaded, and the number of people on the list is low,`nonce`/`hash` Strategy.

## Performance monitoring and optimization
- Core Web Vitals: LCP (Maximum Content Drawing 2.5s), FID/IP (Interactive Delay ~100ms), CLS (Budget Off ~0.1).
- Performance API:`PerformanceObserver`, `performance.timing`(Navigation timer),`PerformanceResourceTiming`.
- Optimization method: code split, picture lazy load, preload (`<link rel="preload">`I'm not sure what I'm talking about.
- Memory leaks check: Chrome DevTools Memory panel, snapshot comparison, time allocation.

## Interview trail template
- What steps have been taken between input URLs and page renderings?
- What performances have you made on your projects? How have the effects been quantified?
- The CORS pre-screening request failed. What's the line?
- How to locate memory leaks on the page on the line?
