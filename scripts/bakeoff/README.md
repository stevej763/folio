# Filing summary bake-off

Throwaway scripts used to choose the model and prompt for filing summaries (findings in
`docs/llm-filing-summaries-plan.md`). Not part of the app. Run from this directory.

    python3 -m venv venv && ./venv/bin/pip install 'anthropic<1' pypdf    # <1 for the system Python 3.9

    export EDGAR_USER_AGENT=...        # needed for SEC downloads, as in .env
    ./venv/bin/python bakeoff.py fetch # downloads sample filings; --csv live.csv to use your own
    export ANTHROPIC_API_KEY=...
    ./venv/bin/python bakeoff.py run   # Haiku vs Sonnet, writes data/results.md
    ./venv/bin/python uk.py            # RNS only, Haiku, final prompt rules, writes data/uk-results.md

Downloads and results go in `data/`, which is not committed.
