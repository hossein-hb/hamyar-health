import React from 'react';
import PatientHomePage from './PatientHomePage';

/**
 * B2-07: Accessible Patient Home Page
 * Wraps PatientHomePage to maintain backward compatibility with Sprint 1 imports
 */
export default function PatientDashboardWireframe(props) {
  return <PatientHomePage {...props} />;
}
