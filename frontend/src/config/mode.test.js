function loadWith(storage, publicUrl, fn) {
  const saved = { storage: process.env.REACT_APP_STORAGE, publicUrl: process.env.PUBLIC_URL };
  process.env.REACT_APP_STORAGE = storage;
  process.env.PUBLIC_URL = publicUrl;
  try {
    jest.isolateModules(fn);
  } finally {
    // Assigning undefined to process.env would store the string "undefined"
    if (saved.storage === undefined) delete process.env.REACT_APP_STORAGE;
    else process.env.REACT_APP_STORAGE = saved.storage;
    if (saved.publicUrl === undefined) delete process.env.PUBLIC_URL;
    else process.env.PUBLIC_URL = saved.publicUrl;
  }
}

test("TC-S40: standalone builds turn off server-only features", () => {
  loadWith("standalone", "/FITMM", () => {
    const { STANDALONE, FEATURES, publicPath } = require("./mode");
    expect(STANDALONE).toBe(true);
    expect(Object.values(FEATURES).every((on) => on === false)).toBe(true);
    expect(publicPath("data/exercise-library.json")).toBe("/FITMM/data/exercise-library.json");
  });
  loadWith("", "", () => {
    const { STANDALONE, FEATURES, publicPath } = require("./mode");
    expect(STANDALONE).toBe(false);
    expect(Object.values(FEATURES).every((on) => on === true)).toBe(true);
    expect(publicPath("/data/x.json")).toBe("/data/x.json");
  });
});

test("TC-S41: standalone sign-in pages show no Google or Apple buttons", () => {
  loadWith("standalone", "", () => {
    const { SocialButtons, OrDivider } = require("../auth/AuthLayout");
    expect(SocialButtons({ onSelect: () => {}, busy: false })).toBeNull();
    expect(OrDivider({})).toBeNull();
  });
  loadWith("", "", () => {
    const { SocialButtons, OrDivider } = require("../auth/AuthLayout");
    expect(SocialButtons({ onSelect: () => {}, busy: false })).not.toBeNull();
    expect(OrDivider({})).not.toBeNull();
  });
});
