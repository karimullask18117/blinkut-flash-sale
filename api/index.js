const forwardHeaders = (headers) => {
  const result = new Headers(headers);
  ["host", "connection", "content-length", "transfer-encoding"].forEach((name) => {
    result.delete(name);
  });
  return result;
};

export default {
  fetch: async (request) => {
    const incomingUrl = new URL(request.url);
    const pathParam = incomingUrl.searchParams.get("path");
    const path = pathParam ? `/api/${pathParam}` : incomingUrl.pathname;

    const backendUrl = path.startsWith("/api/stores/")
      || path.startsWith("/api/waiting-room/")
      ? process.env.CATALOG_BACKEND_URL
      : path.startsWith("/api/checkout")
        || path.startsWith("/api/payments/")
        || path.startsWith("/api/orders/")
        ? process.env.CHECKOUT_BACKEND_URL
        : process.env.INVENTORY_BACKEND_URL || process.env.BACKEND_URL;

    if (!backendUrl) {
      return Response.json({ error: "Backend URL is not configured" }, { status: 503 });
    }

    try {
      const target = new URL(path, backendUrl);
      target.search = incomingUrl.search;
      target.searchParams.delete("path");

      const body = ["GET", "HEAD"].includes(request.method)
        ? undefined
        : await request.arrayBuffer();

      const upstream = await fetch(target, {
        method: request.method,
        headers: forwardHeaders(request.headers),
        body,
        redirect: "manual",
      });

      const responseHeaders = new Headers({
        "Content-Type": upstream.headers.get("content-type") || "application/json",
      });
      const upstreamText = await upstream.text();
      return new Response(upstreamText, {
        status: upstream.status,
        headers: responseHeaders,
      });
    } catch (error) {
      console.error("Backend proxy failed", error);
      return Response.json({ error: "Backend unavailable" }, { status: 502 });
    }
  },
};
