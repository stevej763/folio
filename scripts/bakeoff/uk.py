"""UK-only check: recent non-routine RNS from a spread of companies, Haiku 5.5, revised prompt."""
import sys, os, json, re, urllib.parse
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bakeoff as b, anthropic

NOISY = ("transaction in own shares", "total voting rights", "admission to trading", "block listing", "blocklisting",
         "holding(s) in company", "director declaration", "form 8", "publication of", "notice of agm", "doc re")
RULES = (" Do not add up or calculate totals or percentages yourself: quote only figures the text states, or list "
         "the parts. Write dates like 8 December 2026 and use British English.")
NAMES = ["BP P.L.C.", "VODAFONE GROUP PUBLIC LIMITED COMPANY", "AVIVA PLC", "J SAINSBURY PLC",
         "ROLLS-ROYCE HOLDINGS PLC", "ASTRAZENECA PLC", "GAMES WORKSHOP GROUP PLC", "JD WETHERSPOON PLC",
         "B&M EUROPEAN VALUE RETAIL S.A.", "RENTOKIL INITIAL PLC", "PERSIMMON PUBLIC LIMITED COMPANY", "DUNELM GROUP PLC"]

picked, types = [], {}
for name in NAMES:
    q = urllib.parse.urlencode({"filter[entity.legalName]": name})
    records = json.loads(b.get("https://api.gleif.org/api/v1/lei-records?" + q)[0])["data"]
    if not records:
        print("no LEI:", name); continue
    body = {"from": 0, "size": 60, "sort": "publication_date", "sortorder": "desc",
            "criteriaObj": {"criteria": [{"name": "lei", "value": records[0]["id"]}]}}
    hits = [h["_source"] for h in json.loads(b.get("https://api.data.fca.org.uk/search?index=nsm-search", body)[0])["hits"]["hits"]]
    hits = [h for h in hits if h.get("download_link") and not (h.get("type") or "").lower().startswith(NOISY)]
    # two per company, favouring announcement types not yet covered
    for _ in range(2):
        if not hits: break
        h = min(hits, key=lambda x: types.get(x.get("type"), 0))
        hits = [x for x in hits if x.get("type") != h.get("type")]
        types[h.get("type")] = types.get(h.get("type"), 0) + 1
        picked.append(dict(company=name.title(), source="FCA_NSM", type=h.get("type"), title=h.get("headline") or h.get("type"),
                           url="https://data.fca.org.uk/artefacts/" + h["download_link"]))

client, rows, cost = anthropic.Anthropic(), [], 0.0
for f in picked:
    try:
        b.document(f)
    except Exception as e:
        f.update(text="", error=type(e).__name__)
    if len(f["text"]) < 200:
        f["summary"] = "NO TEXT " + f.get("error", ""); continue
    content = "Company: %s\nFiling type: %s\nTitle: %s\n\n%s" % (f["company"], f["type"], f["title"], f["text"])
    r = client.messages.create(model="claude-haiku-5-5", max_tokens=300, system=b.STYLES["short"] + RULES,
                               extra_body={"thinking": {"type": "disabled"}}, messages=[{"role": "user", "content": content}])
    f["summary"] = " ".join(x.text for x in r.content if x.type == "text")
    cost += (r.usage.input_tokens * 0.1 + r.usage.output_tokens * 0.5) / 1e6
json.dump(picked, open(os.path.join(b.DATA, "uk.json"), "w"), indent=1)
md = ["# UK RNS check (Haiku 5.5)", ""]
for i, f in enumerate(picked, 1):
    md += ["## %d. %s: %s" % (i, f["company"], f["title"]), "%s, %s, [source](%s)" % (f["type"], f.get("kind"), f["url"]), "", f["summary"], ""]
open(os.path.join(b.DATA, "uk-results.md"), "w").write("\n".join(md))
for i, f in enumerate(picked, 1):
    src = f["text"].replace(",", "")
    odd = [n for n in (x.rstrip(".,").replace(",", "") for x in re.findall(r"\d[\d,]*\.?\d*", f["summary"])) if n not in src]
    print("\n%d. %s | %s | %s | %s chars | words %d | not verbatim %s\n%s" % (i, f["company"], f["type"], f.get("kind"), f.get("chars"), len(f["summary"].split()), odd, f["summary"]))
print("\ncalls cost $%.4f" % cost)
