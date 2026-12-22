const readRawBody = (request) => new Promise((resolve, reject) => {
  const chunks = [];
  request.on("data", (chunk) => chunks.push(Buffer.from(chunk)));
  request.on("end", () => resolve(Buffer.concat(chunks)));
  request.on("error", reject);
});

const forwardHeaders = (headers) => {
  const result = {};
  for (const [name, value] of Object.entries(headers || {})) {
    if (!["host", "connection", "content-length", "transfer-encoding"].includes(name.toLowerCase())) {
      result[name] = value;
    }
  }
  return result;
};

module.exports = async (request, response) => {
  const incomingUrl = new URL(request.url, "http://localhost");
  const path = incomingUrl.pathname;
  const backendUrl = path.startsWith("/api/stores/")
    || path.startsWith("/api/waiting-room/")
    ? process.env.CATALOG_BACKEND_URL
    : path.startsWith("/api/checkout")
      || path.startsWith("/api/payments/")
      || path.startsWith("/api/orders/")
      ? process.env.CHECKOUT_BACKEND_URL
      : process.env.INVENTORY_BACKEND_URL || process.env.BACKEND_URL;

  if (!backendUrl) {
    response.status(503).json({ error: "Backend URL is not configured" });
    return;
  }

  try {
    const target = new URL(incomingUrl.pathname.replace(/^\/api\/?/, "/api/"), backendUrl);
    target.search = incomingUrl.search;

    const body = ["GET", "HEAD"].includes(request.method)
      ? undefined
      : await readRawBody(request);

    const upstream = await fetch(target, {
      method: request.method,
      headers: forwardHeaders(request.headers),
      body,
      redirect: "manual",
    });

    const responseBody = await upstream.arrayBuffer();
    response.status(upstream.status);
    upstream.headers.forEach((value, name) => {
      if (!["content-length", "transfer-encoding", "connection"].includes(name.toLowerCase())) {
        response.setHeader(name, value);
      }
    });
    response.send(Buffer.from(responseBody));
  } catch (error) {
    console.error("Backend proxy failed", error);
    response.status(502).json({ error: "Backend unavailable" });
  }
};

module.exports.config = {
  api: {
    bodyParser: false,
  },
};
