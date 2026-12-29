import { createAsyncThunk, createSlice } from '@reduxjs/toolkit';
import { favouriteApi } from '../../api/favouriteApi';
import { extractErrorMessage } from '../../utils/errorUtils';

export const fetchFavouriteIds = createAsyncThunk(
  'favourites/fetchIds',
  async (_, { rejectWithValue }) => {
    try {
      return await favouriteApi.listIds();
    } catch (err) {
      return rejectWithValue(extractErrorMessage(err, 'Failed to load favourites.'));
    }
  }
);

export const fetchFavourites = createAsyncThunk(
  'favourites/fetchAll',
  async (_, { rejectWithValue }) => {
    try {
      return await favouriteApi.list();
    } catch (err) {
      return rejectWithValue(extractErrorMessage(err, 'Failed to load saved shops.'));
    }
  }
);

export const toggleFavourite = createAsyncThunk(
  'favourites/toggle',
  async ({ shopId, shop, wasSaved }, { rejectWithValue }) => {
    try {
      if (wasSaved) {
        await favouriteApi.remove(shopId);
        return { shopId, favourited: false };
      }
      await favouriteApi.add(shopId);
      return { shopId, favourited: true, shop: shop || null };
    } catch (err) {
      return rejectWithValue({
        shopId,
        previousState: wasSaved,
        message: extractErrorMessage(err, 'Could not update saved shops.'),
      });
    }
  }
);

const favouritesSlice = createSlice({
  name: 'favourites',
  initialState: {
    ids: [],
    items: [],
    loading: false,
    error: null,
  },
  reducers: {
    clearFavourites(state) {
      state.ids = [];
      state.items = [];
      state.loading = false;
      state.error = null;
    },
  },
  extraReducers: (builder) => {
    builder
      .addCase(fetchFavouriteIds.fulfilled, (state, action) => {
        state.ids = Array.isArray(action.payload) ? action.payload : [];
      })
      .addCase(fetchFavourites.pending, (state) => {
        state.loading = true;
        state.error = null;
      })
      .addCase(fetchFavourites.fulfilled, (state, action) => {
        state.loading = false;
        const list = Array.isArray(action.payload) ? action.payload : [];
        state.items = list;
        state.ids = list.map((s) => s.id);
      })
      .addCase(fetchFavourites.rejected, (state, action) => {
        state.loading = false;
        state.error = action.payload;
      })
      // Optimistic toggle (use pre-dispatch wasSaved so state always stays consistent)
      .addCase(toggleFavourite.pending, (state, action) => {
        const { shopId, wasSaved } = action.meta.arg;
        if (wasSaved) {
          state.ids = state.ids.filter((id) => id !== shopId);
          state.items = state.items.filter((s) => s.id !== shopId);
        } else if (!state.ids.includes(shopId)) {
          state.ids.push(shopId);
        }
      })
      .addCase(toggleFavourite.fulfilled, (state, action) => {
        const { shopId, favourited } = action.payload;
        if (favourited && !state.ids.includes(shopId)) {
          state.ids.push(shopId);
        } else if (!favourited) {
          state.ids = state.ids.filter((id) => id !== shopId);
          state.items = state.items.filter((s) => s.id !== shopId);
        }
      })
      .addCase(toggleFavourite.rejected, (state, action) => {
        const { shopId, previousState } = action.payload || {};
        if (!shopId) return;
        if (previousState && !state.ids.includes(shopId)) {
          state.ids.push(shopId);
        } else if (!previousState) {
          state.ids = state.ids.filter((id) => id !== shopId);
        }
      });
  },
});

export const { clearFavourites } = favouritesSlice.actions;

export const selectFavouriteIds = (state) => state.favourites.ids;
export const selectIsFavourite = (shopId) => (state) => state.favourites.ids.includes(shopId);

export default favouritesSlice.reducer;
