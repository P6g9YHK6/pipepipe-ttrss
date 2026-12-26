# Accessibility

The plugin adds channels, videos and a settings page to PipePipe, and there is a [demo](https://p6g9yhk6.github.io/pipepipe-ttrss/) in the browser. The aim for both is [WCAG 2.2](https://www.w3.org/TR/WCAG22/) level AA. Nobody has certified it.

## What works

**In PipePipe**

- Everything the plugin shows uses PipePipe's own lists, settings and dialogs, so text size, themes and TalkBack work as in the rest of the app
- Every setting has its explanation as text under it
- The connection test writes its result as text, a tick or a cross and what happened, never by colour alone. It stays until it is closed and can be copied

**In the demo**

- Everything can be reached and used with the keyboard, and the place where it is shows
- Every screen has a description, and what it is for is announced when it changes
- Nothing moves when the system asks for reduced motion, and light or dark follows the system
- Without JavaScript, all screens show in order
- axe-core finds no problem on any screen, in light, dark and at phone width. That's checked on every change (`scripts/site-test.mjs`)

## Known limits

- **Test and sync now** and **Category for new channels** are switches that work as buttons, because PipePipe has no buttons for plugins. A screen reader says "on" or "off", which means nothing there
- Problems in PipePipe itself can't be fixed here
- None of it has been tested by someone who relies on a screen reader, so reports are very welcome

## Reporting a problem

[Open an issue](https://github.com/P6g9YHK6/pipepipe-ttrss/issues/new/choose) and say what got in the way, and which screen reader or setting is used. The plugin, PipePipe and Android versions help too.
