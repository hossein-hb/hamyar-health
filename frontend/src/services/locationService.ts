import { apiRequest } from './apiClient';

export interface LocationItem {
  id: number;
  name: string;
  slug?: string;
  provinceId?: number;
}

/** One entry of GET /locations/cities/{id}/districts: it has a name only. */
export interface DistrictItem {
  name: string;
}

export const locationService = {
  listProvinces: () => apiRequest<LocationItem[]>('/locations/provinces'),

  listCities: (provinceId: number) =>
    apiRequest<LocationItem[]>(`/locations/provinces/${provinceId}/cities`),

  listDistricts: (cityId: number) =>
    apiRequest<DistrictItem[]>(`/locations/cities/${cityId}/districts`)
};
