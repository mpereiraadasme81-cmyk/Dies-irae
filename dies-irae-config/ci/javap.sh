MC=$(find ~/.gradle/caches/fabric-loom -name "minecraft-merged*26.4*.jar" | grep -v sources | head -1)
javap -cp "$MC" -p net.minecraft.client.Minecraft | grep -i "screen\|gui"
javap -cp "$MC" -p net.minecraft.client.gui.screens.Screen | grep -v "lambda"
javap -cp "$MC" -p net.minecraft.client.gui.components.AbstractWidget | grep -i "active\|visible"
javap -cp "$MC" -p 'net.minecraft.client.gui.components.StringWidget$TextOverflow'
