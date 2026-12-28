# Dots sprite atlas

avatar_matrix_source.png is the exact source image supplied as the matrix reference. avatar_default.png is the only derived edit: the original open mouth was closed with a matching line-art smile while the rest of the character was preserved. avatar_default_atlas.png is a 10 x 10 RGBA8888 texture atlas with 100 fixed 256 x 256 cells. avatar_default_atlas.json is an Aseprite-compatible hash manifest. It records the cell rectangle, duration, mouth state, eye state and animation tag for every frame.

The frame tags are idle, talk and talk_blink. Idle uses frames 0-39 and contains neutral mouth movement plus timed blinks. Talk uses frames 40-79 and cycles closed, small, open and wide mouth shapes. Talk_blink uses frames 80-99 and combines speech shapes with blink timing.

Use the manifest duration values as the playback clock. The character body is already baked into every cell. A future character only needs the same atlas and manifest contract with its own character id.

The atlas is deliberately pre-rendered. The runtime selects frames and does not redraw the eyes or mouth procedurally. Every frame derives from the corrected closed-mouth master, so there is no unrelated face or chin mark carried between frames.
