# Code rules

These apply to people and agents. `plugins/xcore/src/test/java/org/xcore/plugin/ArchitectureRulesTest.java` enforces the first and the last.

- A `@Singleton` has one constructor. Prefer Lombok `@RequiredArgsConstructor` over a hand-written one.
- Tests never get their own constructor, setter or `protected` hook in production code. Build the class with mocks, or through a `<Class>Fixture` in the test sources (see `MapServiceFixture`).
- No null checks on injected dependencies. Injected beans are never null in production; if a test passes null, fix the test.
- Do not add a sync twin to an async method or the other way round.
- Test fakes (`InMemory*`) live in `src/test`, not `src/main`.
- When a new UI replaces an old one, delete the old one in the same change.
- Keep source files under 500 lines. The allowlists in `ArchitectureRulesTest` only shrink: remove an entry when you fix it, never add one.
