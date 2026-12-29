package com.carnage.modernui.core;

import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.io.InputStream;

/** Font metrics shared by the Minecraft bridge and the offline settings preview. */
public final class SettingsTypeface {
   public static final Font FONT;
   public static final int HEIGHT;
   public static final int BASELINE;
   public static final Font MENU_FONT;
   public static final int MENU_HEIGHT;
   public static final int MENU_BASELINE;
   public static final FontRenderContext CONTEXT = new FontRenderContext(null, true, true);

   static {
      try (InputStream stream = SettingsTypeface.class.getResourceAsStream("/assets/slate/font/lato-regular.ttf")) {
         if (stream == null) throw new IllegalStateException("Missing settings font");
         FONT = Font.createFont(Font.TRUETYPE_FONT, stream).deriveFont(13f);
         var bounds = FONT.createGlyphVector(CONTEXT, "Ag").getPixelBounds(CONTEXT, 0, 0);
         HEIGHT = bounds.height;
         BASELINE = -bounds.y;
         MENU_FONT = FONT.deriveFont(8f);
         var menuBounds = MENU_FONT.createGlyphVector(CONTEXT, "Ag").getPixelBounds(CONTEXT, 0, 0);
         MENU_HEIGHT = menuBounds.height;
         MENU_BASELINE = -menuBounds.y;
      } catch (Exception error) {
         throw new ExceptionInInitializerError(error);
      }
   }

   private SettingsTypeface() { }
}
