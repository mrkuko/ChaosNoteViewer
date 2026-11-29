-- Pictures of a note, version 5. Canonical for every client.

-- The note's pictures as a JSON object from a short name to the picture as a data URL, e.g.
-- {"img01.png": "data:image/png;base64,iVBORw0..."}. The description shows a picture where it names it in
-- Markdown, ![img01.png](img01.png). A name is 1 to 40 characters of A-Z a-z 0-9 . _ - and starts with a letter
-- or digit. A picture is "data:image/<png|jpeg|gif|webp>;base64," followed by its base64 data.
-- Synced: it is part of the encrypted note content (field "images", an object of strings; a note from a client
-- that doesn't know it has no pictures). An entry that breaks the rules above is dropped, not an error.
-- The whole encrypted note must fit a Firestore document (1 MiB), so a client keeps description and pictures
-- together under about 650 000 characters.
ALTER TABLE notes ADD COLUMN images TEXT NOT NULL DEFAULT '{}';

PRAGMA user_version = 5;
