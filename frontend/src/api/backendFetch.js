import { STANDALONE } from "../config/mode";

/**
 * fetch() for FITTMM API calls. Server builds go to the network; standalone
 * builds answer the same routes from browser storage (see local/localApi.js),
 * so the pages don't need to know which one they're talking to.
 */
export async function backendFetch(url, options = {}) {
  if (!STANDALONE) return fetch(url, options);
  const { handleLocalRequest } = await import("../local/localApi");
  return handleLocalRequest(url, options);
}
