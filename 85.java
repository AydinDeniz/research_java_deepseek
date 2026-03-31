// ImageUploadApplication.java
@SpringBootApplication
public class ImageUploadApplication {
    public static void main(String[] args) {
        SpringApplication.run(ImageUploadApplication.class, args);
    }
}

// ImageController.java
@Controller
@RequiredArgsConstructor
public class ImageController {
    private final ImageService imageService;

    @GetMapping("/")
    public String gallery(Model model) {
        model.addAttribute("images", imageService.getAllImages());
        return "gallery";
    }

    @PostMapping("/upload")
    public String handleFileUpload(@RequestParam("file") MultipartFile file, 
                                  RedirectAttributes redirectAttributes) {
        try {
            ImageInfo imageInfo = imageService.processImage(file);
            redirectAttributes.addFlashAttribute("message", 
                "Successfully uploaded: " + imageInfo.getOriginalFileName());
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", 
                "Error uploading file: " + e.getMessage());
        }
        return "redirect:/";
    }
}

// ImageService.java
@Service
public class ImageService {
    private static final Path UPLOAD_ROOT = Paths.get("uploads");
    private static final Path THUMBNAIL_DIR = UPLOAD_ROOT.resolve("thumbnails");
    private static final int THUMBNAIL_WIDTH = 200;
    private static final int THUMBNAIL_HEIGHT = 200;

    @PostConstruct
    public void init() throws IOException {
        Files.createDirectories(UPLOAD_ROOT);
        Files.createDirectories(THUMBNAIL_DIR);
    }

    public ImageInfo processImage(MultipartFile file) throws IOException {
        String originalFileName = file.getOriginalFilename();
        String fileExtension = FilenameUtils.getExtension(originalFileName);
        String uniqueName = UUID.randomUUID().toString() + "." + fileExtension;
        
        Path originalPath = UPLOAD_ROOT.resolve(uniqueName);
        Files.copy(file.getInputStream(), originalPath, StandardCopyOption.REPLACE_EXISTING);
        
        Path thumbnailPath = THUMBNAIL_DIR.resolve(uniqueName);
        generateThumbnail(originalPath, thumbnailPath);
        
        return new ImageInfo(uniqueName, originalFileName);
    }

    private void generateThumbnail(Path source, Path target) throws IOException {
        Thumbnails.of(source.toFile())
            .size(THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT)
            .outputFormat("jpg")
            .outputQuality(0.8)
            .toFile(target.toFile());
    }

    public List<ImageInfo> getAllImages() throws IOException {
        return Files.list(THUMBNAIL_DIR)
            .filter(Files::isRegularFile)
            .map(path -> new ImageInfo(
                path.getFileName().toString(),
                path.getFileName().toString()))
            .collect(Collectors.toList());
    }
}

// ImageInfo.java
@Data
@AllArgsConstructor
public class ImageInfo {
    private String fileName;
    private String originalFileName;
}