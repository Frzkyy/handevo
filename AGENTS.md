# Agent Operating Rules

These instructions govern all AI agents and developers working in this project.

## 1. First inspect, then plan

Before modifying files:

1. Inspect the repository tree and current Git status.
2. Read existing README files, project instructions, Gradle files, source code, tests, and documentation.
3. Identify the existing architecture and conventions.
4. Compare the repository with the requirements in `docs/`.
5. Produce a concise implementation plan and list ambiguities.
6. Do not overwrite existing working code merely to match a preferred template.

If the repository is empty, create the Android project using the architecture documented here. If it already contains an implementation, preserve working conventions unless a documented reason justifies changing them.

## 2. What the agent may create or modify

The agent may create and modify files required to implement this application, including:

- Kotlin source files under the Android app source tree.
- Jetpack Compose screens and reusable UI components.
- ViewModels, state models, navigation, and domain use cases.
- Room entities, DAOs, database configuration, and explicit migrations.
- Repository implementations and database queries.
- Export/report generation code.
- Unit, database, and UI tests.
- Gradle configuration and dependency declarations when required.
- Android resources, themes, icons, strings, and app metadata.
- Project documentation directly related to this application.
- Build and test configuration.

The agent may reorganize application source files when it improves clarity, but must document substantial structural changes.

## 3. What the agent must not modify without explicit approval

Do not:

- Change the product scope or remove required features.
- Change clinical definitions, compliance formulas, or observation semantics without approval from the project owner and clinical/PPI stakeholder.
- Add patient names, medical record numbers, diagnoses, or other patient-identifying fields.
- Add cloud services, analytics, advertising, telemetry, or external data transmission.
- Add authentication providers or paid services.
- Add a backend, remote database, or account system.
- Add unrelated features.
- Delete historical data or implement destructive database reset behavior.
- Use destructive Room migrations in a production path.
- Change application identity, package name, signing configuration, or release credentials without approval.
- Modify secrets, keystores, signing passwords, or local environment files.
- Edit files outside the project workspace.
- Modify Git history, force-push, or publish releases without explicit authorization.
- Add dependencies without checking maintenance, compatibility, license, and necessity.

If a change is necessary but falls into this restricted list, stop and request approval. Explain the reason and impact.

## 4. Protected business rules

These rules must remain invariant unless formally changed:

1. One observation is one hand hygiene opportunity.
2. One observation is associated with exactly one WHO Moment.
3. Multiple observations for the same personnel member on the same date are valid.
4. Gloves do not replace hand hygiene and do not automatically imply compliance.
5. A performed hand hygiene action must have a valid method.
6. A not-performed opportunity is non-compliant.
7. Daily reset means switching the date-filtered view, not deleting records.
8. Historical observations remain available after personnel deactivation.
9. Dashboard and Excel calculations must use the same domain calculation rules.
10. No patient-identifying data is collected.

## 5. Engineering rules

- Keep UI, domain logic, and data access separate.
- Do not put business calculations inside Composable functions.
- Use Kotlin type safety and explicit domain models.
- Use Coroutines and Flow appropriately.
- Use Room transactions for multi-step persistence operations.
- Use explicit database migrations.
- Avoid `GlobalScope`.
- Avoid swallowing exceptions.
- Do not show success until the operation has actually succeeded.
- Prevent accidental duplicate taps without preventing legitimate repeated observations.
- Do not hardcode production statistics or fake records.
- Do not leave non-functional buttons or unfinished TODOs in a claimed complete feature.
- Keep dependencies minimal and justify new dependencies.
- Use accessible labels and minimum 48dp touch targets.

## 6. Testing and verification

For every feature:

1. Add or update tests.
2. Run relevant tests.
3. Run the applicable Gradle build.
4. Report exact commands and actual outcomes.
5. Do not claim tests passed if they were not run.
6. Do not claim the app is bug-free; report known limitations and residual risks.

Critical tests include date boundaries, zero-observation periods, multiple observations per person, inactive personnel with history, database migrations, and Excel output integrity.

## 7. Documentation maintenance

When implementation changes affect behavior, update the corresponding documentation under `docs/`.

Do not silently rewrite requirements to match an implementation shortcut. If a requirement cannot be met, document the limitation and ask for a decision.

Keep `docs/07-DECISIONS-AND-OPEN-QUESTIONS.md` current. Record approved changes with date, decision, rationale, and impact.

## 8. Agent completion report

At the end of each task or phase, report:

- Summary of changes.
- Files created, modified, or deleted.
- Requirements completed.
- Tests and build commands executed.
- Actual test/build results.
- Known defects and limitations.
- Decisions or approvals still needed.
- Recommended next task.

Never state that a feature is complete merely because code was generated.
