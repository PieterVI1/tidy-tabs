package com.tidytabs.ui;

import java.awt.Image;

/** Item icons for the panel; {@code onLoaded} runs once an icon that's still loading is ready. */
interface ItemIcons
{
	Image get(int itemId, Runnable onLoaded);
}
