import { apiRequest } from './apiClient';

export interface LocationItem {
  id: number;
  name: string;
  slug?: string;
}

export const locationService = {
  listProvinces: () => apiRequest<LocationItem[]>('/locations/provinces'),

  listCities: (provinceId: number) =>
    apiRequest<LocationItem[]>(`/locations/provinces/${provinceId}/cities`),

  listDistricts: (cityId: number) =>
    apiRequest<LocationItem[]>(`/locations/cities/${cityId}/districts`)
};
