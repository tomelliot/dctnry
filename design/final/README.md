Final mock-ups, one file per screen. Each `<section class="screen" id="…">` is one state; open
`search.html#empty` etc. in a browser, or run `node design/render.mjs` to re-render every state into
`design/screens/<screen>/final[-<state>]-{light,dark}.png` (the first state is `final-light.png`).
`final.css` holds the shared component styles and is the reference for the Compose implementation.
