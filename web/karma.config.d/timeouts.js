// Las pruebas contra el emulador de Firebase juegan partidas enteras: tardan más que los 2 s de Mocha.
config.set({
    client: { mocha: { timeout: 300000 } },
    browserNoActivityTimeout: 300000,
    // Mientras dibuja muchas pantallas seguidas, la página no llega a contestarle a Karma en 5 s.
    pingTimeout: 60000,
});
