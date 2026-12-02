# star-names — one-off name-augmentation tool

`augment_names.py` merges star names from two public catalogs into
`source-data/names/en.csv` and `source-data/names/universal.csv`:

- **IAU proper names** (e.g. "Deneb") — added as the star's primary English name unless the
  star already has one (existing primaries always win; spelling conflicts are logged and the
  IAU form is added as a secondary name).
- **Bayer designations** — spelled-out English form ("Alpha Cygni") in `en.csv` and the
  compact universal form ("α Cyg") in `universal.csv`, both secondary (`is_primary=0`), so
  they are searchable but never used as map labels.
- **Flamsteed designations** ("50 Cyg") — secondary, `universal.csv`.

Like `tools/harvest-v1/`, this is a data-preparation script, not a build step: run it, review
the CSV diff and the match report it prints, and commit the result. Re-running is idempotent.

```
python3 augment_names.py          # from this directory; rewrites source-data/names/*.csv
```

## Inputs (`data/`)

| File | Source | License |
|---|---|---|
| `IAU-CSN.txt` | [IAU Catalog of Star Names](https://www.pas.rochester.edu/~emamajek/WGSN/IAU-CSN.txt), IAU Working Group on Star Names, 2022-04-04 edition | CC BY 4.0 |
| `bsc5_extract.txt` | Column extract of the [Yale Bright Star Catalogue, 5th ed.](http://tdc-www.harvard.edu/catalogs/bsc5.html) (`bsc5.dat`) | Public-domain catalog data |

The BSC5 extract keeps only the columns the script needs and was produced with:

```
curl -sL http://tdc-www.harvard.edu/catalogs/bsc5.dat.gz | gunzip | \
  cut -c1-14,26-31,76-90,103-107,110-114 > data/bsc5_extract.txt
```

(Extract columns, 1-indexed: 1-4 HR, 5-7 Flamsteed, 8-10 Bayer, 11 superscript,
12-14 constellation, 15-20 HD, 21-35 RA/Dec J2000, 36-40 Vmag, 41-45 B-V.)

## Matching

`source-data/stars.csv` carries no HIP/HD identifiers, so BSC5 records are matched to catalog
stars positionally. See the module docstring in `augment_names.py` for the algorithm and the
empirical basis of the tolerances (the catalog's rounded coordinates leave a clean gap between
true matches and wrong neighbours). Reading the printed match report is part of any re-run:
ambiguous pairs get no designation, shared system designations go to the brightest component,
and primary-name conflicts always keep the existing name.

## Positions (`update_positions.py`)

`stars.csv` inherited positions rounded to 1-2 decimals (up to ~4.5 arcmin off), so star dots
sat off the accurate constellation-figure vertices. `python3 update_positions.py` sets `ra_deg`
and `dec_deg` of every BSC5-matched star to the BSC5 J2000 position (5 decimals) and lists the
rest in `data/position_unmatched.txt`; those keep their old position. Because a better position
can resolve a pair the match had rejected as ambiguous, the script repeats the match until it
stops changing. Run it before `join_bv.py` and `augment_names.py` (both depend on the match).

Ids are permanent and never change, so the `jHHMMSS±DDMMSS` ids still encode the old rounded
position and no longer agree with `ra_deg`/`dec_deg` (up to ~4.5 arcmin). Treat them as opaque.

## B-V colour (`join_bv.py`)

`python3 join_bv.py` adds the `bv` column to `source-data/stars.csv` using the same BSC5 match
as `augment_names.py`, and rewrites `data/bv_coverage.txt`, which lists every star left without
a value (no BSC5 match, a match dropped as ambiguous, or a BSC5 record with no B-V). Those stars
keep an empty `bv`. `python3 -m unittest test_join_bv` (run in CI) fails if the column or the
coverage file is stale, or coverage drops.
