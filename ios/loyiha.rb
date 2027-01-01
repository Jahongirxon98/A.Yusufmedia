# Xcode loyihasini yaratadi: ruby loyiha.rb (gem install xcodeproj)
require 'xcodeproj'
Dir.chdir(__dir__)
pr = Xcodeproj::Project.new('RamzFilmMedia.xcodeproj', false, 56)
app = pr.new_target(:application, 'RamzFilmMedia', :ios, '17.0', nil, :swift)
unit = pr.new_target(:unit_test_bundle, 'RamzFilmMediaTests', :ios, '17.0', nil, :swift)
ui = pr.new_target(:ui_test_bundle, 'RamzFilmMediaUITests', :ios, '17.0', nil, :swift)
add = lambda { |dir, name, t|
  g = pr.main_group.find_subpath(name, true); g.set_source_tree('SOURCE_ROOT'); g.set_path(dir)
  Dir["#{dir}/*.swift"].sort.each { |f| t.add_file_references([g.new_file(File.basename(f))]) }
  g
}
add.('App/Engine', 'Dvigatel', app)
add.('App/UI', 'Ekranlar', app)
add.('Tests', 'Sinovlar', unit)
add.('UITests', 'EkranSinovlari', ui)
r = pr.main_group.find_subpath('Resurslar', true); r.set_source_tree('SOURCE_ROOT'); r.set_path('App/Resources')
app.add_resources([r.new_file('Assets.xcassets'), r.new_file('PrivacyInfo.xcprivacy')])
r.new_file('Info.plist')
v = r.new_variant_group('InfoPlist.strings')
%w[uz ru].each { |l| f = v.new_file("#{l}.lproj/InfoPlist.strings"); f.name = l }
app.add_resources([v])
pk = pr.new(Xcodeproj::Project::Object::XCLocalSwiftPackageReference); pk.relative_path = 'AYCore'; pr.root_object.package_references << pk
[app, unit].each { |t|
  d = pr.new(Xcodeproj::Project::Object::XCSwiftPackageProductDependency); d.product_name = 'AYCore'; d.package = pk; t.package_product_dependencies << d
  b = pr.new(Xcodeproj::Project::Object::PBXBuildFile); b.product_ref = d; t.frameworks_build_phase.files << b
}
s = app.new_shell_script_build_phase('Umumiy fayllar'); s.shell_script = "\"$SRCROOT/yig.sh\"\n"; s.always_out_of_date = '1'
[unit, ui].each { |t| t.add_dependency(app) }
pr.root_object.known_regions = %w[en Base uz ru]; pr.root_object.development_region = 'uz'
pr.root_object.attributes['LastUpgradeCheck'] = '1600'
pr.root_object.attributes['TargetAttributes'] = { ui.uuid => { 'TestTargetID' => app.uuid }, unit.uuid => { 'TestTargetID' => app.uuid } }
common = { 'SWIFT_VERSION' => '5.0', 'IPHONEOS_DEPLOYMENT_TARGET' => '17.0', 'ENABLE_USER_SCRIPT_SANDBOXING' => 'NO', 'CODE_SIGN_STYLE' => 'Automatic', 'DEVELOPMENT_TEAM' => '', 'TARGETED_DEVICE_FAMILY' => '1', 'MARKETING_VERSION' => '1.0.0', 'CURRENT_PROJECT_VERSION' => '1', 'SWIFT_STRICT_CONCURRENCY' => 'minimal' }
pr.targets.each { |t| t.build_configurations.each { |c| c.build_settings.merge!(common) } }
app.build_configurations.each { |c| c.build_settings.merge!('PRODUCT_BUNDLE_IDENTIFIER' => 'uz.ramzfilm.media', 'PRODUCT_NAME' => 'RamzFilmMedia', 'INFOPLIST_FILE' => 'App/Resources/Info.plist', 'GENERATE_INFOPLIST_FILE' => 'NO', 'ASSETCATALOG_COMPILER_APPICON_NAME' => 'AppIcon', 'ASSETCATALOG_COMPILER_GLOBAL_ACCENT_COLOR_NAME' => 'AccentColor', 'LD_RUNPATH_SEARCH_PATHS' => ['$(inherited)', '@executable_path/Frameworks']) }
unit.build_configurations.each { |c| c.build_settings.merge!('PRODUCT_BUNDLE_IDENTIFIER' => 'uz.ramzfilm.media.tests', 'GENERATE_INFOPLIST_FILE' => 'YES', 'TEST_HOST' => '$(BUILT_PRODUCTS_DIR)/RamzFilmMedia.app/RamzFilmMedia', 'BUNDLE_LOADER' => '$(TEST_HOST)') }
ui.build_configurations.each { |c| c.build_settings.merge!('PRODUCT_BUNDLE_IDENTIFIER' => 'uz.ramzfilm.media.uitests', 'GENERATE_INFOPLIST_FILE' => 'YES', 'TEST_TARGET_NAME' => 'RamzFilmMedia') }
# Xcode versiyasiga bog‘liq Foundation havolasi kerak emas: Swift uni o‘zi ulaydi
pr.targets.each { |t| t.frameworks_build_phase.files.select { |f| f.file_ref && f.file_ref.path.to_s.include?('Foundation.framework') }.each { |f| r0 = f.file_ref; f.remove_from_project; r0.remove_from_project if r0.referrers.empty? } }
pr.files.select { |f| f.path.to_s.include?('Foundation.framework') }.each(&:remove_from_project)
pr.save
sc = Xcodeproj::XCScheme.new
sc.configure_with_targets(app, unit); sc.add_test_target(ui)
sc.save_as(pr.path, 'RamzFilmMedia', true)
puts pr.targets.map(&:name).join(', ')
