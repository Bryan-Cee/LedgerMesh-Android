# Classification Test Bench User Guide

## Open the test bench

Open **Settings** and select **Classification Test Bench**.

## Run the built-in baseline

1. Select **Load 50-message baseline**. The app validates the bundled synthetic dataset and shows total, valid, invalid, and duplicate record counts.
2. Confirm the synthetic-only checkbox if importing or pasting your own fixtures. The built-in baseline is already trusted as synthetic.
3. Select **Run Classification Test**.
4. Review the end-to-end pass/fail/unscored totals, field-level metrics, failure groups, and individual records. Select a record to expand its expected and actual output, parser profile/pattern, extraction confidence, parse error, and field mismatches.
5. Use **Export CSV** or **Export JSON** to save the run to a destination you choose.

## Import labeled JSON or CSV

Select **Import JSON** or **Import CSV**, confirm that the file contains synthetic test messages only, and choose a file with the exact dataset schema. The CSV header names and order must match the bundled sample. JSON requires every schema key even when its value is `null`. Imports larger than 1 MB, invalid records, duplicate IDs/messages, and sensitive-looking content are rejected or reported before execution.

## Paste messages

Paste one synthetic SMS per line. Use `SENDER|message body` to specify a sender; without the delimiter, the app uses `SYNTHETIC-PASTE`. Select **Add pasted messages (unscored)**, then run. Pasted cases exercise production parsing but have no expected labels, so they are marked unscored rather than counted as accurate.

## Interpret results

`PASS` means all non-null expected assertions match. `FAIL` means one or more asserted values mismatch or are not produced. `UNSUPPORTED` on an individual field means the production classifier does not expose that output. Metrics show supported accuracy and coverage separately; `N/A` means there is no supported prediction to score. A correct amount or direction alone does not make a case pass.

The current parser/category suggester do not expose event type, income classification, reporting treatment, review decision, duplicate status, category confidence, classifier explanation, or matched category rule. Failures on those expected fields are real gaps in the current production interface, not errors repaired by the test bench.

## Isolation and reset

The bench never reads the device SMS inbox and never writes test cases or results to the financial ledger. Runs are in memory. **Reset** clears only the current test data and results. Exports contain the imported synthetic fixture and its test predictions; save them only to a location you intend.
