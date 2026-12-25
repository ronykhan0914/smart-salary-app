declare module 'react-native-compass-heading' {
  export interface CompassHeadingData {
    heading: number;
    accuracy: number;
  }

  const CompassHeading: {
    start(
      degreeUpdateRate: number,
      callback: (data: CompassHeadingData) => void,
    ): void;
    stop(): void;
  };

  export default CompassHeading;
}
