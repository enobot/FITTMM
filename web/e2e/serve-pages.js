// I want to test the real production build the same way GitHub Pages serves it:
// everything lives under /FITTMM/, and any address that isn't a real file gets
// 404.html (a copy of the app) so React Router can take over.
// Usage: node serve-pages.js <build folder> <port>
const http = require("http");
const fs = require("fs");
const path = require("path");

const buildFolder = path.resolve(process.argv[2] || "../frontend/build");
const port = Number(process.argv[3] || 4173);
const basePath = "/FITTMM";

const contentTypes = {
    ".html": "text/html; charset=utf-8",
    ".js": "text/javascript",
    ".css": "text/css",
    ".json": "application/json",
    ".svg": "image/svg+xml",
    ".png": "image/png",
    ".ico": "image/x-icon",
    ".woff2": "font/woff2",
    ".woff": "font/woff",
    ".txt": "text/plain",
};

function findFile(urlPath) {
    if (!urlPath.startsWith(basePath)) {
        return null;
    }
    let relativePath = urlPath.slice(basePath.length) || "/";
    if (relativePath.endsWith("/")) {
        relativePath += "index.html";
    }
    const filePath = path.join(buildFolder, relativePath);
    // I don't want "../" in a URL to reach files outside the build folder
    if (!filePath.startsWith(buildFolder)) {
        return null;
    }
    if (fs.existsSync(filePath) && fs.statSync(filePath).isFile()) {
        return filePath;
    }
    return null;
}

const server = http.createServer((request, response) => {
    const urlPath = decodeURIComponent(request.url.split("?")[0]);
    const filePath = findFile(urlPath);
    if (!filePath) {
        response.writeHead(404, { "Content-Type": contentTypes[".html"] });
        fs.createReadStream(path.join(buildFolder, "404.html")).pipe(response);
        return;
    }
    const type = contentTypes[path.extname(filePath)] || "application/octet-stream";
    response.writeHead(200, { "Content-Type": type });
    fs.createReadStream(filePath).pipe(response);
});

server.listen(port, "127.0.0.1", () => {
    console.log(`Serving ${buildFolder} at http://127.0.0.1:${port}${basePath}/`);
});
