# Desk Clock

A fullscreen landscape clock for a phone in a holder. No ads, no accounts, no internet permission.

- Swipe left or right: change theme
- Swipe up or down: brightness
- Double-tap: night mode on or off
- Press and hold: settings
- Go back twice: close

`./build.sh` builds `DeskClock.apk` on Ubuntu 24.04 (the packages it needs are listed at the top of the file).

The first build makes its own signing key, `desk-clock.keystore`. Keep that file and never commit it: updates
only install over the app if they are signed with the same key.

The digit shapes in `assets/digits.txt` come from open-licensed fonts (SIL Open Font License): Bebas Neue,
Bevan, Alfa Slab One, Cinzel, Stick No Bills, Philosopher, Yeseva One and JetBrains Mono. The pixel digits,
the cat and the night mode digits were drawn for this app.
