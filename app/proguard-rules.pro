# kotlinx.serialization bringt eigene Regeln mit; Modellklassen zusätzlich behalten.
-keep class ch.rolfwalker.eidgenoss.model.** { *; }
-keep class ch.rolfwalker.eidgenoss.net.** { *; }
-keep class ch.rolfwalker.eidgenoss.game.SavedGame { *; }
-keep class ch.rolfwalker.eidgenoss.widget.GameSnapshot** { *; }
