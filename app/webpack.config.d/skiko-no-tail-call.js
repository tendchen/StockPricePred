// Register skiko-no-tail-call-loader to work around WebKit Bug 329421 (CMP-10986)
// causing a blank screen on Safari 27.2 / iOS 27.2.x.
(function () {
    const fs = require("fs");
    const path = require("path");

    function findLoaderPath(startDir) {
        let dir = startDir;
        for (let i = 0; i < 10; i++) {
            const candidate = path.join(dir, "app", "webpack", "skiko-no-tail-call-loader.cjs");
            if (fs.existsSync(candidate)) {
                return candidate;
            }
            const parent = path.dirname(dir);
            if (parent === dir) break;
            dir = parent;
        }
        throw new Error(
            "skiko-no-tail-call.js: could not locate app/webpack/skiko-no-tail-call-loader.cjs from " + startDir
        );
    }

    const loaderPath = findLoaderPath(__dirname);
    config.module = config.module || {};
    config.module.rules = config.module.rules || [];
    config.module.rules.push({
        test: /(?:[\\/]skiko|\.(?:uninstantiated|import-object))\.mjs$/,
        use: [loaderPath],
    });
})();
