# XCore UI Kit

Internal components shared by XCore server menus and the AdminTools client. The module targets Java 17, exports [xcore-ui](../xcore-ui) and has no dependency on sessions, storage, networking or a specific bundle.

Use `Kit` for windows, headers, cards, rows and actions. Pass translated text from the feature. Choose a topic with `Accent`, measure with `TextWidth` and pass the available width through the entire view. Server menus use `Screen.each` or `Screen.compact` for the client's screen. A floating window uses the width available inside its frame.

Run `./gradlew :libs:xcore-ui-kit:check :plugins:xcore:test :mods:admin-tools:test` from the root. For shared layout changes, render both the [server fixtures](../../plugins/xcore/tools/ui-render) and the [client scenes](../../mods/admin-tools).
