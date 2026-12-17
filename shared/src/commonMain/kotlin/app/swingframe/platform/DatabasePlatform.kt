package app.swingframe.platform

import app.swingframe.data.db.SwingDb

/** Creates the SQLDelight database with a platform-appropriate SQLite driver. */
expect fun createSwingDatabase(): SwingDb
