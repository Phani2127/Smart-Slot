import { createAsyncThunk, createSlice } from '@reduxjs/toolkit';
import { appointmentApi } from '../../api/appointmentApi';
import { extractErrorMessage } from '../../utils/errorUtils';

export const fetchCustomerAppointments = createAsyncThunk(
  'appointments/fetchMine',
  async (params = {}, { rejectWithValue }) => {
    try {
      return await appointmentApi.listMine(params);
    } catch (err) {
      return rejectWithValue(extractErrorMessage(err, 'Failed to load appointments.'));
    }
  }
);

const appointmentsSlice = createSlice({
  name: 'appointments',
  initialState: {
    items: [],
    page: 0,
    totalElements: 0,
    totalPages: 0,
    loading: false,
    error: null,
  },
  reducers: {
    clearAppointments(state) {
      state.items = [];
      state.page = 0;
      state.totalElements = 0;
      state.totalPages = 0;
    },
  },
  extraReducers: (builder) => {
    builder
      .addCase(fetchCustomerAppointments.pending, (state) => {
        state.loading = true;
        state.error = null;
      })
      .addCase(fetchCustomerAppointments.fulfilled, (state, action) => {
        state.loading = false;
        const payload = action.payload;
        if (Array.isArray(payload)) {
          state.items = payload;
          state.totalElements = payload.length;
          state.totalPages = 1;
          state.page = 0;
        } else {
          state.items = payload?.content || [];
          state.page = payload?.page ?? 0;
          state.totalElements = payload?.totalElements ?? 0;
          state.totalPages = payload?.totalPages ?? 0;
        }
      })
      .addCase(fetchCustomerAppointments.rejected, (state, action) => {
        state.loading = false;
        state.error = action.payload;
      });
  },
});

export const { clearAppointments } = appointmentsSlice.actions;
export default appointmentsSlice.reducer;
