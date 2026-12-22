# UI/UX Specification

## 1. Design goal

Create a polished, calm, modern healthcare application that a senior or non-technical observer can use confidently.

The interface should feel professional rather than playful. Use Material 3 as a foundation, but do not accept default styling without deliberate layout and visual refinement.

## 2. UX priorities

1. Make the next action obvious.
2. Minimize typing.
3. Use plain Indonesian labels in the user-facing application unless the owner requests another language.
4. Keep primary actions visually prominent.
5. Make errors understandable and actionable.
6. Avoid accidental destructive actions.
7. Keep the monitoring workflow fast.

## 3. Navigation

Recommended bottom navigation:
- Dashboard
- Monitoring
- Personnel
- History
- Reports

Use persistent text labels with icons. Settings can be reached from a clear top-bar action.

## 4. Accessibility and touch

- Minimum 48dp touch targets.
- Prefer 52–56dp or larger for primary actions.
- Body text should generally be 16sp.
- Avoid tiny helper text.
- Use sufficient contrast.
- Support Android font scaling.
- Add meaningful accessibility semantics.
- Never use color as the only status indicator.
- Avoid tightly packed destructive controls.

## 5. Monitoring flow

Suggested flow:

1. Open Monitoring.
2. Select profession first (required).
3. Optionally enter the person's name. The field must clearly say that it can be skipped.
4. As the observer types, show likely existing people in plain-language suggestions, with profession visible. Exact normalized matches can be presented prominently; fuzzy matches must be labeled as possible matches and require a tap to confirm.
5. If no match is correct, allow “Catat sebagai orang baru” or “Lanjut tanpa nama”.
6. Select one of the five moments using clearly numbered cards.
7. Choose Performed / Not Performed.
8. If performed, choose Handrub / Soap and Water.
9. Choose Gloves: Yes / No / Not Applicable.
10. Optionally enter a note.
11. Save.

After a successful save:
- Show a clear confirmation.
- Keep the observer in the monitoring workflow.
- Reset fields safely for the next record.
- Do not silently retain stale personnel or moment selections if this could cause an incorrect entry.
- Consider a visible “record another observation” state.

Prevent double submission while saving.

## 6. Dashboard

Show the selected period clearly. Use summary cards for:
- Total opportunities.
- Compliant.
- Non-compliant.
- Compliance rate.

Charts should have titles, labels, legends, and accessible descriptions. Keep the most important information above the fold where practical.

## 7. Personnel screen

- Search field.
- Profession filter.
- Large readable personnel rows.
- Clear active/inactive state.
- Obvious add-personnel action.
- Confirmation before deactivation if appropriate.

## 8. History

- Date selector/calendar.
- Daily totals.
- Search/filter where useful.
- Readable observation list.
- Clear edit action.
- Confirmation/undo for deletion.

## 9. Reports

- Date-range selector.
- Clear report contents preview.
- Export button with progress state.
- Clear success state only after the file has been created and validated.
- Provide save and share actions.

## 10. Visual direction

Suggested palette:
- Deep teal or healthcare blue as primary.
- Light neutral background.
- White or near-white surfaces.
- Green for positive compliance status.
- Amber for caution.
- Red for non-compliance or destructive actions.

Use colors consistently and verify contrast. Avoid excessive gradients, shadows, decorative animation, and visual clutter.

## 11. Empty and error states

Every main screen must have:
- A useful empty state.
- A clear next action.
- Loading state where needed.
- Error state with retry or recovery guidance.

Examples:
- Belum ada tenaga kesehatan.
- Belum ada observasi pada tanggal ini.
- Tidak ada data untuk periode yang dipilih.
- File tidak dapat disimpan. Periksa lokasi penyimpanan dan coba lagi.

## 12. Localization

Use Android string resources. Do not hardcode user-facing strings throughout Composables. Initial user-facing language: Indonesian. Use consistent terminology and have the PPI stakeholder validate clinical wording.

## 13. Optional name UX (senior-user requirement)

- Profession is selected first and is mandatory.
- Name field label: **Nama orang (opsional)**.
- Helper text: **Tidak tahu namanya? Lewati saja.**
- Provide a visible action: **Lewati nama**.
- When a likely match is found, use plain language: **Mungkin orang yang sama?**
- Candidate rows must show the saved name and profession.
- Provide clear actions: **Ya, orang ini** and **Bukan, orang lain**.
- Do not show similarity scores, algorithm names, or technical jargon to the observer.
- Do not force the observer to manage aliases manually during routine recording.
- If multiple people have the same or similar name, ask the observer to choose; never silently choose the first result.
- If uncertain, save as a separate new identity only after the observer explicitly chooses that action, or save anonymously if the name is not known.
