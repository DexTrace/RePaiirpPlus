#pragma once
#include <cstdint>
#include <string>
#include <vector>

struct PatchResult {
    bool ok = false;
    int changes = 0;
    std::string message;
};

class ElfPatcher {
public:
    explicit ElfPatcher(std::vector<uint8_t> data);
    const std::vector<uint8_t>& bytes() const { return data_; }
    std::vector<uint8_t>& bytes() { return data_; }

    bool valid() const;
    // Same-length string/symbol-name replacements in raw image (safe w.r.t. layout)
    PatchResult replaceAsciiString(const std::string& from, const std::string& to);
    // Generic byte-pattern replacement (same length required)
    PatchResult replacePattern(const std::vector<uint8_t>& from, const std::vector<uint8_t>& to);
    // Collect exported/global function-like symbols containing token (heuristic)
    std::vector<std::string> findSymbolsContaining(const std::string& token) const;

private:
    std::vector<uint8_t> data_;
};
