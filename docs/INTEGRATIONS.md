# Integrations

| System | Current evidence | Required next work |
| --- | --- | --- |
| Brand assets | Founder-approved Mosaic Stack, exact central source blob 67e993571fffbe0044c3ff1339a5e0c6c1e0afe4 | Native candidate vectors, mask/package/device verification and external rights review remain separate |
| GoreeCloud UI | Local MIT Compose module pinned to upstream 8b06bfb04aef5974fc3b01fb69f6af343aa24cee; separate upstream license | Review newer stable tokens/components and visual fidelity without inventing brand specs |
| GoreeCloud Mesh | No runtime integration | Design opt-in, scoped interoperability; preserve offline use |
| GoreeCloud Identity | No account or central identity flow | Require qualified authorization only for future protected remote actions; local media permissions remain platform-owned |
| GoreeShield | Local privacy controls, explicit sharing disclosure, no Internet permission or automatic upload | Verify consent and metadata handling on device; centralized policy not integrated |
| Wardveil | Local bounds, no original write in editor, system-confirmed trash | Source/dependency/security review and runtime acceptance; no central scanner claim |
| Android MediaStore | Media permissions, thumbnail/viewer streams, pending-row copy/save, trash/restore | 0.1.13-dev candidate cancellation signals for query/thumbnail; test API-level/provider behavior and integrity on synthetic media |
| GitHub Actions | Pinned Actions, JDK 21, Gradle 9.4.1, Android SDK 37.1 build/test/lint | Validate exact candidate, artifacts, signing and release pipeline |

No credentials or private media in source or CI. See gc-ui-compose/UPSTREAM.md and LICENSE; no new third-party dependencies in 0.1.10-dev candidate. Future integration must be opt-in, scoped and recoverable.
