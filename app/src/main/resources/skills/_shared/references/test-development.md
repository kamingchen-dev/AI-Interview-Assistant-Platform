# Test for interview focus (test basis + Case design + Automation + Performance Security)

## Test Foundation
- Software testing defines and aims: detection of defects, validation of needs, quality feedback, not just "see Bug".
- Test process: Needs analysis — test programme — test design — test implementation — defect tracking — test report — regression test.
- Test left shift (Shift-Left): The demand/design phase involves a qualitative activity, early recovery is detected and the cost of defects increases with the phase index.
- Test coverage: Line/branch/path cover, high coverage  High quality test, with a focus on meaningful coverage rather than numbers.
- Test pyramid: Module test (>90% automation) Integration test (60-80%) System/UI test (20-40%) and investment return diminishing.
- Core competitiveness: Business understanding + systematic case design + engineering automation capacity.

## Test case design
- The equivalent classification: Distribute input into the valid/invalid equivalent category, each with representative data, and reduce redundancy.
- Boundary value analysis: The value of the equivalent class boundary is most likely to be errorable, e.g. range [1,100] test 0/1/100/101.
- Decision form: Multi-conditional combination of scenes (e.g. membership x holiday days x price per advance), mapping of conditions and results.
- Scene approach: Simulate the user operating process (main process plus unusual branch) and cover the full business path through the flow chart.
- Error speculator: Empirically extrapolated error points (e.g. file upload: empty/super-sized/virus file/form does not match).
- Status Migration Method: Tests objects with changing status (e.g. order status, elevator status), and verifies the correctness of the state conversion.
- Good test case-by-case criteria: comprehensive coverage, group precision (equivalency free of redundancy), clear boundaries.
- Scene & Question Response Framework: Functional & Compatibility & Network & Security & UI/UX, per dimension.

## Test Type
- Black box test vs White box test: Focus on external behavior vs Focus on internal code logic, use complementaryly.
- Unit testing: Minimum testable units (functions/classes), Mock external dependency, development writing, CI auto-execution.
- Integration testing: interactive validation of multi-module/services, focusing on interface contracts, data transfer, reliance on synergies.
- System testing: Complete system validation, full functionality/performance/security/compatibility coverage.
- Return test: modified to confirm that old functionality is not destroyed and highly dependent on automated usage.
- Receiving and Inspection Test (UT): The operator determines whether the demand is met and is close to the real scene.
- End-to-end test (E2E): Complete business chain validation, from user entrance to final output, in small quantities but of high value.
- Test vs in reverse: Legal input to authenticated normal function vs Illegal input to authenticated abnormal processing capability.

## Automation testing
- ROI formula: (Saved manual test time x execution frequency) - (Script development time + maintenance cost).
- Applied scene: regression test, high degree of certainty of steps, high frequency of execution; not applicable: one-time function, UI frequent changes, exploratory tests.
- Web Automation tools: Selenium (multilingual/multi-browser, mature but slow), Cypress (developmenter friendly, JS-only), Playwright (modernity, multilingual, fast).
- API Test Process: Read API documents — Design cases (normal/unusual/boundary) — Preparing data and authentication requests — Verifying responses and databases.
- API Test Tool: Postman/Reqable/Insomnia, automate return in conjunction with Newman/CI.
- Mobile end automation: Appium (cross platform), Espresso (Android native), XCtest (iOS native).
- CI/CD Integrating: Automatic trigger in Jenkins/GitLab CI/GitHub Actions, test report and failure alarm.

## Performance Test
- Pressure type: load test (expected load-down validation), pressure test (overload-searching limit), stability test (long-term operation detection of leakage).
- Pressure-control process: setting targets (QPS/RT/TPS) — preparation environment (50-80% production) — selection tool — preparation of script — monitoring analysis — modulation — modulation.
- Pressure measurement tools: JMeter (full functionality), k6 (JS script, modernization), Gatling (Scala, high performance), Locust (Python).
- Key indicators: TPS/QPS, response time (P50/P95/P99), error rate, CPU/RAM/disk IO/webband.
- Brackets positioning: database slow queries, connections full, thread pool saturated, network bandwidth, GC pause.

## Security tests
- OWASP Top 10: XSS/SQL Injection/CSRF/Identity Discrepancies/Sensitive Information Disclosure/ Access Control Deactivates etc.
- XSS prevention: explain context-aware output encoding and secure rendering of untrusted input.
- SQL injection prevention: explain parameter binding and safe verification of query handling.
- CSRF Test: Check CSRF Token, SameSite Cookie, Referer check.
- Overstep test: Horizontal overstepping (access to data on other characters), Vertical overstepping (general user access to management interface).

## Bug Processing and Collaboration
- Non-recoverable Bug: Multiple attempts to collect detailed information (steps/logs/creaks/records) from different environments/data — collaborative analysis with development.
- Elements of reporting on deficiencies: title, pre-condition, steps towards restatement, expected results, actual results, severity, priority.
- Bug Life cycle: New Acknowledge confirmation Approgram validation Certificate (or reopen it).
- Enlightened Bug Response Template: Scene Description + Roots Analysis + Repair Process + Follow-up Prevention.

## Interview trail template
- How do you design test examples for login/payment/electricizer live video?
- What's your automated test coverage?
- There's a Bug on the line, but the test environment can't come back. How do you check it out?
- What quality ban have you put together in the CIA/CD? How do you prevent quality retreat?
