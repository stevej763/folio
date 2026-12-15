"""Throwaway bake-off: Haiku 5.5 vs Sonnet 5.5 filing summaries. Not part of the app.

  fetch [--csv live.csv]   download filings, extract text, write data/filings.json (no API key)
  run                      summarise data/filings.json, write data/results.md (needs ANTHROPIC_API_KEY)

CSV columns: company,source,type,title,url   (source = SEC | FCA_NSM | COMPANIES_HOUSE)
"""
import argparse, csv, html, io, json, os, re, time, urllib.parse, urllib.request
from html.parser import HTMLParser

DATA = os.path.join(os.path.dirname(os.path.abspath(__file__)), "data")
MAX_CHARS = 12000  # roughly 4K tokens on the Haiku 5.5 tokenizer
BROWSER_UA = "Mozilla/5.0 (compatible; Folio/0.1)"  # what the app's FCA client sends
PRICES = {"claude-haiku-5-5": (0.10, 0.50), "claude-sonnet-5-5": (2.00, 10.00)}
# Neither model is switched off the same way.
THINKING = {"claude-haiku-5-5": {"type": "disabled"}, "claude-sonnet-5-5": {"type": "between_tools"}}


def get(url, body=None):
    sec = urllib.parse.urlparse(url).hostname.endswith("sec.gov")
    headers = {"User-Agent": os.environ["EDGAR_USER_AGENT"] if sec else BROWSER_UA}
    if body is not None:
        headers["Content-Type"] = "application/json"
        body = json.dumps(body).encode()
    time.sleep(0.6)  # under every source's rate limit
    with urllib.request.urlopen(urllib.request.Request(url, body, headers), timeout=60) as r:
        return r.read(), r.headers.get("Content-Type", "")


class Text(HTMLParser):
    SKIP = {"script", "style", "head", "title", "ix:header"}
    BLOCK = {"p", "div", "tr", "br", "li", "h1", "h2", "h3", "h4", "table"}

    def __init__(self):
        super().__init__()
        self.out, self.skip = [], 0

    def handle_starttag(self, tag, attrs):
        if tag in self.SKIP:
            self.skip += 1
        if tag in self.BLOCK:
            self.out.append("\n")

    def handle_endtag(self, tag):
        if tag in self.SKIP and self.skip:
            self.skip -= 1
        if tag == "td":
            self.out.append(" ")

    def handle_data(self, data):
        if not self.skip:
            self.out.append(data)


def tidy(text):
    text = re.sub(r"[ \t\xa0]+", " ", text)
    return re.sub(r"\s*\n\s*", "\n", text).strip()


def extract(raw, ctype):
    """Returns (kind, text, pages)."""
    if raw[:5] == b"%PDF-":
        from pypdf import PdfReader
        pages = PdfReader(io.BytesIO(raw)).pages
        text = ""
        for page in pages:
            text += (page.extract_text() or "") + "\n"
            if len(text) > MAX_CHARS * 2:
                break
        return "pdf", tidy(text), len(pages)
    parser = Text()
    parser.feed(raw.decode("utf-8", "replace"))
    return "html", tidy("".join(parser.out)), None


def document(f):
    raw, ctype = get(f["url"])
    kind, text, pages = extract(raw, ctype)
    f.update(kind=kind, pages=pages, bytes=len(raw), chars=len(text))
    if f["source"] == "SEC" and f["type"].startswith("8-K"):
        # Skip the cover page, then add the press release the items usually just point to.
        start = re.search(r"Item\s+\d\.\d\d", text)
        text = text[start.start():] if start else text
        folder = f["url"].rsplit("/", 1)[0]
        links = re.findall(r'href="([^"]+)"', raw.decode("utf-8", "replace"))
        exhibit = next((h for h in links if re.search(r"ex[-_]?99|99[-_]?1", h, re.I)), None)
        if not exhibit:
            acc = folder.rsplit("/", 1)[1]
            index = get("%s/%s-%s-%s-index.htm" % (folder, acc[:10], acc[10:12], acc[12:]))[0].decode("utf-8", "replace")
            for row in re.findall(r"<tr[^>]*>.*?</tr>", index, re.S):
                if ">EX-99" in row:
                    exhibit = re.search(r'href="([^"]+)"', row).group(1)
                    break
        if exhibit:
            ex = extract(*get(urllib.parse.urljoin(folder + "/", exhibit)))[1]
            f["exhibit_chars"] = len(ex)
            text = text[:MAX_CHARS // 4] + "\n\nEXHIBIT 99:\n" + ex
    if f.pop("mdna", False):
        heads = list(re.finditer(r"Item\s*[27]\.\s*Management.s\s+Discussion", text, re.I))
        text = text[heads[-1].start():] if heads else ""
    f["text"] = text[:MAX_CHARS]


def sample():
    """Public stand-in for the live table: the same three sources, a few large companies."""
    out = []

    def add(company, source, type_, title, url):
        out.append(dict(company=company, source=source, type=type_, title=title, url=url))

    # RNS: one of each wanted kind across a few issuers.
    wanted = [("results", r"final results|half.?year|interim results|annual financial report"),
              ("results2", r"quarterly results|final results|half.?year|interim"),
              ("trading", r"trading (statement|update)"),
              ("deal", r"acquisition|disposal|offer|merger"),
              ("dealing", r"director/pdmr|pdmr"),
              ("dealing2", r"director/pdmr|pdmr"),
              ("board", r"directorate|board"),
              ("routine", r"transaction in own shares")]
    hits = []
    names = ["Tesco", "Greggs", "Sage"]
    for name, lei_query in [("Tesco", "TESCO PLC"), ("Greggs", "GREGGS PLC"), ("Sage", "THE SAGE GROUP PLC.")]:
        q = urllib.parse.urlencode({"filter[entity.legalName]": lei_query})
        records = json.loads(get("https://api.gleif.org/api/v1/lei-records?" + q)[0])["data"]
        if not records:
            print("no LEI for", name)
            continue
        body = {"from": 0, "size": 100, "sort": "publication_date", "sortorder": "desc",
                "criteriaObj": {"criteria": [{"name": "lei", "value": records[0]["id"]}]}}
        res = json.loads(get("https://api.data.fca.org.uk/search?index=nsm-search", body)[0])
        hits += [(name, h["_source"]) for h in res["hits"]["hits"]]
    used = set()
    for i, (label, pattern) in enumerate(wanted):
        ordered = sorted(hits, key=lambda x: (names.index(x[0]) - i) % len(names))
        for name, h in ordered:
            key = h.get("disclosure_id")
            words = (h.get("type") or "") + " " + (h.get("headline") or "")
            if key not in used and h.get("download_link") and re.search(pattern, words, re.I):
                used.add(key)
                add(name, "FCA_NSM", h.get("type"), h.get("headline") or h.get("type"),
                    "https://data.fca.org.uk/artefacts/" + h["download_link"])
                break
        else:
            print("no RNS matched", label)

    # SEC
    picks = [("Apple", "0000320193", ["8-K", "8-K:2.02", "10-Q", "4"]), ("Microsoft", "0000789019", ["8-K:2.02", "10-K"]),
             ("NVIDIA", "0001045810", ["8-K:2.02", "4"])]
    for name, cik, forms in picks:
        recent = json.loads(get("https://data.sec.gov/submissions/CIK%s.json" % cik)[0])["filings"]["recent"]
        for spec in forms:
            form, _, item = spec.partition(":")
            i = next((i for i, v in enumerate(recent["form"]) if v == form and item in recent["items"][i]), None)
            if i is None:
                print("no", form, name)
                continue
            acc = recent["accessionNumber"][i].replace("-", "")
            items = recent["items"][i]
            add(name, "SEC", form, form + (" items " + items if items else ""),
                "https://www.sec.gov/Archives/edgar/data/%d/%s/%s" % (int(cik), acc, recent["primaryDocument"][i]))

    # Companies House: public filing-history pages, so no API key is needed here.
    base = "https://find-and-update.company-information.service.gov.uk"
    for name, number, label, pattern in [
            ("Tesco", "00445790", "accounts", r"accounts made up"),
            ("Greggs", "00502851", "officers", r"appointment|termination"),
            ("Greggs", "00502851", "accounts", r"accounts made up"),
            ("Sage", "02231246", "resolutions", r"resolution|articles")]:
        for page_no in range(1, 9):
            page = get("%s/company/%s/filing-history?page=%d" % (base, number, page_no))[0].decode()
            found = None
            for row in re.findall(r"<tr[^>]*>.*?</tr>", page, re.S):
                link = re.search(r'href="(/company/%s/filing-history/[^"]+/document\?format=pdf[^"]*)"' % number, row)
                cells = [tidy(re.sub(r"<[^>]+>", " ", html.unescape(c))).replace("\n", " ")
                         for c in re.findall(r"<td[^>]*>(.*?)</td>", row, re.S)]
                title = next((c for c in cells if re.search(pattern, c, re.I)), None)
                if link and title:
                    found = (title[:150], base + html.unescape(link.group(1)))
                    break
            if found:
                add(name, "COMPANIES_HOUSE", label, *found)
                break
        else:
            print("no CH document for", name, label)
    return out


def fetch(args):
    os.makedirs(DATA, exist_ok=True)
    filings = list(csv.DictReader(open(args.csv))) if args.csv else sample()
    filings += [dict(f, type=f["type"] + " (from MD&A)", mdna=True) for f in filings if f["type"] in ("10-K", "10-Q")]
    for f in filings:
        try:
            document(f)
        except Exception as e:  # a failed fetch is a finding, not a reason to stop
            f.update(text="", chars=0, error="%s: %s" % (type(e).__name__, e))
        print("%-15s %-10s %-32s %-5s %8s chars %s %s" % (
            f["source"], f["company"], f["type"][:32], f.get("kind", "-"), f["chars"],
            "+ex99 %d" % f["exhibit_chars"] if "exhibit_chars" in f else "", f.get("error", "")))
    json.dump(filings, open(os.path.join(DATA, "filings.json"), "w"), indent=1)


BASE = ("You summarise regulatory filings for a private investor who owns or watches the company. "
        "Use only the text provided. Say what happened and what it means for a shareholder, with the key "
        "figures. No investment advice. No preamble and do not restate the title or company name as an "
        "opening. If the text is routine, say so plainly. If it does not contain enough to tell, reply "
        "exactly INSUFFICIENT. ")
STYLES = {"line": BASE + "Answer in one sentence of at most 30 words.",
          "short": BASE + "Answer in two or three sentences, at most 70 words."}


def run(args):
    import anthropic
    client = anthropic.Anthropic()
    filings = json.load(open(os.path.join(DATA, "filings.json")))
    rows, totals = [], {}
    for n, f in enumerate(filings, 1):
        if len(f["text"]) < 200:
            rows.append((n, f, "-", "-", "_no usable text (%d chars)_ %s" % (len(f["text"]), f.get("error", "")),
                         0, 0, 0.0))
            continue
        content = "Company: %s\nFiling type: %s\nTitle: %s\n\n%s" % (f["company"], f["type"], f["title"], f["text"])
        for model, (pin, pout) in PRICES.items():
            for style, system in STYLES.items():
                try:
                    r = client.messages.create(
                        model=model, max_tokens=300, system=system,
                        extra_body={"thinking": THINKING[model]},
                        messages=[{"role": "user", "content": content}])
                except anthropic.AuthenticationError:
                    raise SystemExit("The API key was rejected.")
                except anthropic.APIError as e:
                    if "credit balance is too low" in str(e):
                        raise SystemExit("No API credit on this key's organisation; nothing was summarised.")
                    rows.append((n, f, model, style, "_error: %s_" % e.__class__.__name__, 0, 0, 0.0))
                    print(n, model, style, e)
                    continue
                text = " ".join(b.text for b in r.content if b.type == "text")
                if r.stop_reason != "end_turn":
                    text = "_[%s]_ %s" % (r.stop_reason, text)
                tin, tout = r.usage.input_tokens, r.usage.output_tokens
                cost = (tin * pin + tout * pout) / 1e6
                rows.append((n, f, model, style, text, tin, tout, cost))
                t = totals.setdefault((model, style), [0, 0, 0, 0.0])
                t[0] += 1; t[1] += tin; t[2] += tout; t[3] += cost
                print(n, model, style, tin, tout)

    def cell(s):
        return str(s).replace("|", "\\|").replace("\n", " ")

    lines = ["# Filing summary bake-off", "", "## Filings", "",
             "| # | Company | Source | Type | Text | Chars | Link |", "|---|---|---|---|---|---|---|"]
    for n, f in enumerate(filings, 1):
        lines.append("| %d | %s | %s | %s | %s | %d | [open](%s) |" % (
            n, cell(f["company"]), f["source"], cell(f["type"]), f.get("kind", "-"), f["chars"], f["url"]))
    lines += ["", "## Totals", "", "| Model | Style | Calls | Avg in | Avg out | Cost per filing | Cost per 1,000 |",
              "|---|---|---|---|---|---|---|"]
    for (model, style), (calls, tin, tout, cost) in totals.items():
        lines.append("| %s | %s | %d | %d | %d | $%.6f | $%.2f |" % (
            model, style, calls, tin / calls, tout / calls, cost / calls, cost / calls * 1000))
    lines += ["", "## Summaries", "", "| # | Filing | Model | Style | Summary | In | Out | Cost |",
              "|---|---|---|---|---|---|---|---|"]
    for n, f, model, style, text, tin, tout, cost in rows:
        lines.append("| %d | %s: %s | %s | %s | %s | %d | %d | $%.6f |" % (
            n, cell(f["company"]), cell(f["title"][:60]), model.replace("claude-", ""), style, cell(text),
            tin, tout, cost))
    out = os.path.join(DATA, "results.md")
    open(out, "w").write("\n".join(lines) + "\n")
    print("wrote", out, "total $%.3f" % sum(t[3] for t in totals.values()))


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("command", choices=["fetch", "run"])
    p.add_argument("--csv")
    a = p.parse_args()
    {"fetch": fetch, "run": run}[a.command](a)
