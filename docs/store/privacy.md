# Privacy nutrition label

The binary does not collect data and does not track.

| App Store Connect question | Answer |
| --- | --- |
| Data used to track you | No |
| Data linked to you | No |
| Data not linked to you | No |
| Contact info, location, identifiers, usage, diagnostics | Not collected |
| Tracking domains | None |
| ATT prompt | Not used |
| Game Center | Not used |
| Accounts | None |
| Network | None. Airplane mode is a supported way to play. |

`strike/PrivacyInfo.xcprivacy` declares no tracking and no collected data types.

[ASSUMPTION] SwiftData and the system touch file timestamps and user defaults inside the app container. The manifest therefore declares `NSPrivacyAccessedAPICategoryFileTimestamp` (C617.1) and `NSPrivacyAccessedAPICategoryUserDefaults` (CA92.1). Those reasons cover access inside the app. They are not a claim that the game reads a user’s files or shares defaults.

The owner still needs a privacy-policy URL in App Store Connect. The page can state the table above.
