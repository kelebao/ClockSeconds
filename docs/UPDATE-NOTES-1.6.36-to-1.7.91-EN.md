# ClockSeconds Update Notes (v1.6.36 to v1.7.91)

This document is self-contained. It covers all user-facing changes from the previous official release v1.6.36 (vc616) to v1.7.91 (vc779). Current version: versionCode 779, versionName 1.7.91; modern build is 1.7.91-api102.

## Highlights

1. **Status-bar clock freeze fixed.** Since vc700, the synchronous reapply after a plain system `setText` reused stale `BASE_TEXT` and wrote the previous minute back over the new one. vc776 refreshes `BASE_TEXT` before rebuilding. A 10-minute ColorOS15 sample advanced every minute.
2. **Cross-device watchdog.** vc777 no longer watches only one ColorOS clock. Every recognized status-bar clock instance has its own heartbeat; any instance silent for more than 90 seconds is rewritten with the current time. Other ROMs are covered only when the module can identify their clock; no cross-vendor device test was performed.
3. **Stacked date width bridge.** vc773-vc775 account for the real two-line date width in `StatClock`, `MiuiClock`, and `policy.Clock` measurement, fixing clipped time or seconds on ColorOS15/16 at large date sizes.
4. **Interaction and visuals.** Added a long-press floating clock toggle, digit style modes, gradient phase preservation across rotation, status-bar icon color fixes, and exclusion of radio buttons from card press tilt.
5. **Release packages.** Since vc770, official packages no longer include widgets. Only modern/legacy release APKs are published; diagnostic packages are not uploaded.

## Stability and verification

- Four-package gate passed: modern/legacy, debug/release, unit tests, i18n, version codes/names, production signature.
- ColorOS15/16 regression: seconds off with date prefix, seconds off without date, and seconds on with date prefix all advanced normally.
- ColorOS15 10-minute sample: every minute advanced; the watchdog did not false-trigger.
- Production signature SHA-256: 2850e82a5c4e001eb19e1d4d340bfaca049ebea1abc4f1940c02c8065137b82e.

## Version index (vc617 to vc779)

| versionCode | versionName |
|---:|---|
| 779 | 1.7.91 |
| 777 | 1.7.89 |
| 776 | 1.7.88 |
| 775 | 1.7.87 |
| 774 | 1.7.86 |
| 773 | 1.7.85 |
| 771 | 1.7.83 |
| 770 | 1.7.82 |
| 769 | 1.7.81 |
| 768 | 1.7.80 |
| 767 | 1.7.79 |
| 766 | 1.7.78 |
| 757 | 1.7.77 |
| 756 | 1.7.76 |
| 755 | 1.7.75 |
| 754 | 1.7.74 |
| 753 | 1.7.73 |
| 750 | 1.7.70 |
| 749 | 1.7.69 |
| 748 | 1.7.68 |
| 747 | 1.7.67 |
| 746 | 1.7.66 |
| 745 | 1.7.65 |
| 744 | 1.7.64 |
| 743 | 1.7.63 |
| 742 | 1.7.62 |
| 741 | 1.7.61 |
| 740 | 1.7.60 |
| 739 | 1.7.59 |
| 738 | 1.7.58 |
| 737 | 1.7.57 |
| 736 | 1.7.56 |
| 735 | 1.7.55 |
| 734 | 1.7.54 |
| 733 | 1.7.53 |
| 732 | 1.7.52 |
| 731 | 1.7.51 |
| 730 | 1.7.50 |
| 729 | 1.7.49 |
| 728 | 1.7.48 |
| 727 | 1.7.47 |
| 726 | 1.7.46 |
| 725 | 1.7.45 |
| 702 | 1.7.22 |
| 701 | 1.7.21 |
| 700 | 1.7.20 |
| 693 | 1.7.13 |
| 692 | 1.7.12 |
| 691 | 1.7.11 |
| 682 | 1.7.02 |
| 681 | 1.7.01 |
| 680 | 1.7.00 |
| 679 | 1.6.99 |
| 678 | 1.6.98 |
| 677 | 1.6.97 |
| 676 | 1.6.96 |
| 673 | 1.6.93 |
| 672 | 1.6.92 |
| 671 | 1.6.91 |
| 670 | 1.6.90 |
| 662 | 1.6.82 |
| 661 | 1.6.81 |
| 660 | 1.6.80 |
| 659 | 1.6.79 |
| 658 | 1.6.78 |
| 657 | 1.6.77 |
| 656 | 1.6.76 |
| 655 | 1.6.75 |
| 654 | 1.6.74 |
| 653 | 1.6.73 |
| 652 | 1.6.72 |
| 651 | 1.6.71 |
| 650 | 1.6.70 |
| 649 | 1.6.69 |
| 648 | 1.6.68 |
| 637 | 1.6.57 |
| 636 | 1.6.56 |
| 635 | 1.6.55 |
| 634 | 1.6.54 |
| 633 | 1.6.53 |
| 632 | 1.6.52 |
| 631 | 1.6.51 |
| 628 | 1.6.48 |
| 627 | 1.6.47 |
| 626 | 1.6.46 |
| 625 | 1.6.45 |
| 624 | 1.6.44 |
| 623 | 1.6.43 |

Note: vc778 was an internal experiment. Reducing the safety margin to 8dp did not change the measured gap, so it was removed and replaced by the vc779 rollback release.