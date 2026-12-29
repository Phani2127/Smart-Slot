import { createAsyncThunk, createSlice } from '@reduxjs/toolkit';
import { categoryApi } from '../../api/categoryApi';
import { shopApi } from '../../api/shopApi';
import { ownerApi } from '../../api/ownerApi';
import { extractErrorMessage } from '../../utils/errorUtils';

const OWNER_SHOP_KEY = 'smartslot_selected_owner_shop_id';

export const fetchCategories = createAsyncThunk(
  'shops/fetchCategories',
  async (_, { rejectWithValue }) => {
    try {
      const data = await categoryApi.list();
      return Array.isArray(data) ? data : data?.content || [];
    } catch (err) {
      return rejectWithValue(extractErrorMessage(err, 'Failed to load categories.'));
    }
  }
);

export const fetchPublicShops = createAsyncThunk(
  'shops/fetchPublicShops',
  async ({ mode = 'search', params }, { rejectWithValue }) => {
    try {
      if (mode === 'nearby' && params.lat !== undefined && params.lng !== undefined) {
        return await shopApi.nearby(params);
      }
      return await shopApi.search(params);
    } catch (err) {
      return rejectWithValue(extractErrorMessage(err, 'Failed to load shops.'));
    }
  }
);

export const fetchOwnerShops = createAsyncThunk(
  'shops/fetchOwnerShops',
  async (_, { rejectWithValue }) => {
    try {
      const data = await ownerApi.listShops();
      return Array.isArray(data) ? data : data?.content || [];
    } catch (err) {
      return rejectWithValue(extractErrorMessage(err, 'Failed to load your shops.'));
    }
  }
);

const initialSelectedOwnerShopId = (() => {
  try {
    return localStorage.getItem(OWNER_SHOP_KEY) || null;
  } catch {
    return null;
  }
})();

const shopsSlice = createSlice({
  name: 'shops',
  initialState: {
    categories: [],
    categoriesLoaded: false,
    items: [],
    page: 0,
    size: 12,
    totalElements: 0,
    totalPages: 0,
    loading: false,
    error: null,
    searchMode: 'search',
    activeShopsRequestId: null,
    ownerShops: [],
    ownerShopsLoading: false,
    ownerShopsError: null,
    selectedOwnerShopId: initialSelectedOwnerShopId,
  },
  reducers: {
    setSelectedOwnerShopId(state, action) {
      state.selectedOwnerShopId = action.payload;
      try {
        if (action.payload) localStorage.setItem(OWNER_SHOP_KEY, action.payload);
        else localStorage.removeItem(OWNER_SHOP_KEY);
      } catch {
        // ignore
      }
    },
    clearOwnerShops(state) {
      state.ownerShops = [];
      state.selectedOwnerShopId = null;
      try {
        localStorage.removeItem(OWNER_SHOP_KEY);
      } catch {
        // ignore
      }
    },
  },
  extraReducers: (builder) => {
    builder
      .addCase(fetchCategories.fulfilled, (state, action) => {
        state.categories = action.payload;
        state.categoriesLoaded = true;
      })
      .addCase(fetchPublicShops.pending, (state, action) => {
        state.activeShopsRequestId = action.meta.requestId;
        state.loading = true;
        state.error = null;
        state.searchMode = action.meta.arg.mode || 'search';
      })
      .addCase(fetchPublicShops.fulfilled, (state, action) => {
        // Ignore stale out-of-order responses so "search" never overwrites "nearby"
        if (state.activeShopsRequestId && action.meta.requestId !== state.activeShopsRequestId) {
          return;
        }
        state.loading = false;
        state.searchMode = action.meta.arg.mode || 'search';
        const payload = action.payload;
        if (Array.isArray(payload)) {
          state.items = payload;
          state.totalElements = payload.length;
          state.totalPages = 1;
          state.page = 0;
        } else {
          state.items = payload?.content || [];
          state.page = payload?.page ?? 0;
          state.size = payload?.size ?? 12;
          state.totalElements = payload?.totalElements ?? 0;
          state.totalPages = payload?.totalPages ?? 0;
        }
      })
      .addCase(fetchPublicShops.rejected, (state, action) => {
        if (state.activeShopsRequestId && action.meta.requestId !== state.activeShopsRequestId) {
          return;
        }
        state.loading = false;
        state.error = action.payload;
      })
      .addCase(fetchOwnerShops.pending, (state) => {
        state.ownerShopsLoading = true;
        state.ownerShopsError = null;
      })
      .addCase(fetchOwnerShops.fulfilled, (state, action) => {
        state.ownerShopsLoading = false;
        state.ownerShops = action.payload;
        const exists = action.payload.some((s) => s.id === state.selectedOwnerShopId);
        if (!exists) {
          state.selectedOwnerShopId = action.payload[0]?.id || null;
          try {
            if (state.selectedOwnerShopId) {
              localStorage.setItem(OWNER_SHOP_KEY, state.selectedOwnerShopId);
            } else {
              localStorage.removeItem(OWNER_SHOP_KEY);
            }
          } catch {
            // ignore
          }
        }
      })
      .addCase(fetchOwnerShops.rejected, (state, action) => {
        state.ownerShopsLoading = false;
        state.ownerShopsError = action.payload;
      });
  },
});

export const { setSelectedOwnerShopId, clearOwnerShops } = shopsSlice.actions;

export const selectSelectedOwnerShop = (state) =>
  state.shops.ownerShops.find((s) => s.id === state.shops.selectedOwnerShopId) ||
  state.shops.ownerShops[0] ||
  null;

export default shopsSlice.reducer;
