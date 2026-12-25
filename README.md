# GoreeCloud Gallery

**Every photo. Only on your phone.**

A native Android gallery for viewing, finding, organizing and safely sharing the photos and videos on a phone. It is designed to have no internet access at all.

It is free and open source, and it needs no account. There are no ads, trackers or paid features.

> **Planning.** This repository holds documents only. There is no application code, build or release yet.

## What will set it apart

| | |
| --- | --- |
| **Safe Move** | An original stays until its copy has been checked, even if the phone stops halfway |
| **Clean Share** | See the private details inside a photo and remove them from the copy you share |
| **Date Repair** | Find photos with wrong dates and fix them, with every change shown first |
| **Private Search** | Search by what a photo shows and the words in it, on the phone. An optional add-on |
| **Hand-Over** | Let someone swipe through only the photos you picked |
| **Space Review** | Find duplicates, bursts and very large videos. You choose, and Trash comes first |

## How it will be built

| Part | Technology |
| --- | --- |
| App | Kotlin and Jetpack Compose with [GoreeCloud UI](https://github.com/GoreeCloud/gc-ui) |
| Moves | One tested engine, shared with [GoreeCloud Files](https://github.com/GoreeCloud/files) |
| Recognition | Open models that run on the phone, in a separate add-on |
| Platform | Android 11 and later. Planned and untested |

## Find your way around

- [Roadmap](docs/ROADMAP.md)
- [Planned features](docs/PLANNED%20FEATURES.md) and [implemented features](docs/IMPLEMENTED%20FEATURES.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Integrations](docs/INTEGRATIONS.md)
- [Competitive objectives](docs/COMPETITIVE-OBJECTIVES.md)
- [Security and privacy](SECURITY.md)
- [Changelogs](docs/CHANGELOGS.md)

## Setup

There is nothing to install or build yet. To check the documents, run `python3 scripts/check_docs.py`.

## License

[Apache-2.0](LICENSE). No outside code is included yet. The name and icon are not covered by the code license.

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.1 |
| External document version | 1.0.0 |
| Last edited | 2026-12-25T16:01:33+00:00 |
