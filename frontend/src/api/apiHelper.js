import axiosInstance from './axiosInstance';

/**
 * Removes empty-string, null, and undefined keys from query params.
 */
export function cleanParams(params) {
  const cleaned = {};
  Object.entries(params || {}).forEach(([k, v]) => {
    if (v !== '' && v !== null && v !== undefined) {
      cleaned[k] = v;
    }
  });
  return cleaned;
}

/**
 * Lightweight wrapper around axiosInstance providing consistent HTTP method
 * signatures, blob error parsing, and a single extension point for errors.
 */
export class ApiHelper {
  async post(uri, data, config = {}) {
    try {
      return await axiosInstance.post(this.getUrl(uri), data, config);
    } catch (error) {
      return this.handleError(error, config);
    }
  }

  async get(uri, params = null, responseType, config = {}) {
    try {
      const finalConfig = {
        ...config,
        ...(params ? { params } : {}),
        ...(responseType ? { responseType } : {}),
      };
      return await axiosInstance.get(this.getUrl(uri), finalConfig);
    } catch (error) {
      if (responseType === 'blob' && error?.response?.data instanceof Blob) {
        try {
          const text = await error.response.data.text();
          error.response.data = JSON.parse(text);
        } catch {
          // leave blob data untouched if it is not valid JSON
        }
      }
      return this.handleError(error, config);
    }
  }

  async put(uri, data, config = {}) {
    try {
      return await axiosInstance.put(this.getUrl(uri), data, config);
    } catch (error) {
      return this.handleError(error, config);
    }
  }

  async patch(uri, data, mergePatch = false, headers, params) {
    try {
      const config = {};
      if (mergePatch) {
        config.headers = {
          'Content-Type': 'application/merge-patch+json',
        };
      }
      if (params) config.params = params;
      if (headers) config.headers = { ...config.headers, ...headers };

      return await axiosInstance.patch(this.getUrl(uri), data, config);
    } catch (error) {
      return this.handleError(error);
    }
  }

  async delete(uri, data, options = {}, params) {
    try {
      const config = {
        ...options,
        ...(data !== undefined ? { data } : {}),
        ...(params ? { params } : {}),
      };
      return await axiosInstance.delete(this.getUrl(uri), config);
    } catch (error) {
      return this.handleError(error, options);
    }
  }

  getUrl(uri) {
    return `${uri}`;
  }

  handleError(error) {
    return Promise.reject(error);
  }
}

export const apiHelper = new ApiHelper();
export default apiHelper;
