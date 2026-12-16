// Compose dibuja con WebGL, y ChromeHeadless de Karma lo apaga (--disable-gpu): acá va por software.
config.set({
    customLaunchers: {
        ChromeHeadlessWebGl: {
            base: "ChromeHeadless",
            flags: ["--use-angle=swiftshader", "--enable-unsafe-swiftshader"],
        },
    },
    browsers: ["ChromeHeadlessWebGl"],
});
