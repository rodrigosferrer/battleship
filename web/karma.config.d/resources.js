// Las pruebas de pantallas leen los textos, las letras y los sonidos de la app: Karma los sirve donde
// los piden Compose y `Res.getUri`, que lo arma a partir de la dirección de la página.
config.files.push({ pattern: "kotlin/composeResources/**", included: false, served: true, watched: false });
config.proxies["/composeResources/"] = "/base/kotlin/composeResources/";
config.proxies["/context.html./composeResources/"] = "/base/kotlin/composeResources/";
